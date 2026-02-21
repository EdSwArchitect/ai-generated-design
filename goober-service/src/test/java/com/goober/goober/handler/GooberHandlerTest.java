package com.goober.goober.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.goober.goober.repository.GooberReadRepository;
import com.goober.goober.repository.GooberWriteRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.junit5.VertxExtension;
import io.vertx.junit5.VertxTestContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.sql.Statement;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@ExtendWith(VertxExtension.class)
class GooberHandlerTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("goober_test")
            .withUsername("goober")
            .withPassword("goober_secret");

    private HttpServer server;
    private int port;

    @BeforeEach
    void setUp(Vertx vertx, VertxTestContext ctx) throws Exception {
        DataSource ds = createDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        try (var c = ds.getConnection(); Statement s = c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS goober_records (
                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                    data JSONB NOT NULL,
                    source_topic TEXT,
                    source_partition INTEGER,
                    source_offset BIGINT,
                    created_at TIMESTAMPTZ DEFAULT NOW(),
                    updated_at TIMESTAMPTZ DEFAULT NOW(),
                    deleted_at TIMESTAMPTZ
                )
                """);
            s.execute("ALTER TABLE goober_records ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ");
            s.execute("TRUNCATE goober_records");
        }

        GooberReadRepository readRepo = new GooberReadRepository(ds);
        GooberWriteRepository writeRepo = new GooberWriteRepository(ds);
        PrometheusMeterRegistry meterRegistry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule()).disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        GooberHandler handler = new GooberHandler(readRepo, writeRepo, objectMapper, meterRegistry);

        Router router = Router.router(vertx);
        router.route().handler(BodyHandler.create());
        router.get("/api/goobers").handler(handler::list);
        router.get("/api/goobers/:id").handler(handler::getById);
        router.post("/api/goobers").consumes("application/json").handler(handler::create);
        router.get("/api/health").handler(handler::health);

        server = vertx.createHttpServer().requestHandler(router);
        server.listen(0).onSuccess(s -> {
            port = s.actualPort();
            ctx.completeNow();
        }).onFailure(ctx::failNow);
    }

    @AfterEach
    void tearDown(VertxTestContext ctx) {
        if (server != null) {
            server.close().onComplete(ar -> ctx.completeNow());
        } else {
            ctx.completeNow();
        }
    }

    @Test
    void health_returnsOk(Vertx vertx, VertxTestContext ctx) {
        vertx.createHttpClient().request(io.vertx.core.http.HttpMethod.GET, port, "localhost", "/api/health")
                .compose(req -> req.send().compose(resp -> {
                    assertThat(resp.statusCode()).isEqualTo(200);
                    return resp.body();
                }))
                .compose(body -> {
                    assertThat(body.toJsonObject().getString("status")).isEqualTo("ok");
                    ctx.completeNow();
                    return io.vertx.core.Future.succeededFuture();
                })
                .onFailure(ctx::failNow);
    }

    @Test
    void list_returnsEmptyWhenNoRecords(Vertx vertx, VertxTestContext ctx) {
        vertx.createHttpClient().request(io.vertx.core.http.HttpMethod.GET, port, "localhost", "/api/goobers")
                .compose(req -> req.send().compose(resp -> {
                    assertThat(resp.statusCode()).isEqualTo(200);
                    return resp.body();
                }))
                .compose(body -> {
                    var json = body.toJsonObject();
                    assertThat(json.getJsonArray("data")).isEmpty();
                    assertThat(json.getInteger("limit")).isEqualTo(20);
                    ctx.completeNow();
                    return io.vertx.core.Future.succeededFuture();
                })
                .onFailure(ctx::failNow);
    }

    @Test
    void create_persistsAndReturns201(Vertx vertx, VertxTestContext ctx) {
        var body = new io.vertx.core.json.JsonObject().put("data", new io.vertx.core.json.JsonObject().put("name", "test").put("value", 42));
        vertx.createHttpClient().request(io.vertx.core.http.HttpMethod.POST, port, "localhost", "/api/goobers")
                .compose(req -> req.putHeader("Content-Type", "application/json").send(body.encode()))
                .compose(resp -> {
                    assertThat(resp.statusCode()).isEqualTo(201);
                    return resp.body();
                })
                .compose(b -> {
                    var json = b.toJsonObject();
                    assertThat(json.getString("id")).isNotNull();
                    assertThat(json.getJsonObject("data").getString("name")).isEqualTo("test");
                    assertThat(json.getJsonObject("data").getInteger("value")).isEqualTo(42);
                    ctx.completeNow();
                    return io.vertx.core.Future.succeededFuture();
                })
                .onFailure(ctx::failNow);
    }

    @Test
    void create_withoutData_returns400(Vertx vertx, VertxTestContext ctx) {
        var body = new io.vertx.core.json.JsonObject().put("other", "value");
        vertx.createHttpClient().request(io.vertx.core.http.HttpMethod.POST, port, "localhost", "/api/goobers")
                .compose(req -> req.putHeader("Content-Type", "application/json").send(body.encode()))
                .compose(resp -> {
                    assertThat(resp.statusCode()).isEqualTo(400);
                    ctx.completeNow();
                    return io.vertx.core.Future.succeededFuture();
                })
                .onFailure(ctx::failNow);
    }

    @Test
    void getById_returns404ForUnknown(Vertx vertx, VertxTestContext ctx) {
        vertx.createHttpClient().request(io.vertx.core.http.HttpMethod.GET, port, "localhost", "/api/goobers/00000000-0000-0000-0000-000000000000")
                .compose(req -> req.send())
                .compose(resp -> {
                    assertThat(resp.statusCode()).isEqualTo(404);
                    ctx.completeNow();
                    return io.vertx.core.Future.succeededFuture();
                })
                .onFailure(ctx::failNow);
    }

    private DataSource createDataSource(String url, String user, String pass) {
        HikariConfig hc = new HikariConfig();
        hc.setJdbcUrl(url);
        hc.setUsername(user);
        hc.setPassword(pass);
        return new HikariDataSource(hc);
    }
}
