package com.goober.goober;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.goober.goober.config.AppConfig;
import com.goober.goober.handler.GooberHandler;
import com.goober.goober.metrics.MetricsServer;
import com.goober.goober.repository.GooberReadRepository;
import com.goober.goober.repository.GooberWriteRepository;
import com.goober.goober.schema.DatabaseSchemaInitializer;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.ext.web.handler.CorsHandler;
import io.vertx.ext.web.handler.LoggerHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;

public class GooberMain {

    private static final Logger log = LoggerFactory.getLogger(GooberMain.class);

    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.fromEnv();

        DataSource readDs = config.createReadDataSource();
        DataSource writeDs = config.createWriteDataSource();
        DatabaseSchemaInitializer.init(writeDs);

        GooberReadRepository readRepo = new GooberReadRepository(readDs);
        GooberWriteRepository writeRepo = new GooberWriteRepository(writeDs);
        ObjectMapper objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        PrometheusMeterRegistry meterRegistry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);

        MetricsServer metricsServer = null;
        if (config.isMetricsEnabled()) {
            metricsServer = new MetricsServer(config.getMetricsPort(), meterRegistry);
            metricsServer.start();
        }

        Vertx vertx = Vertx.vertx();
        HttpServer server = vertx.createHttpServer();

        Router router = Router.router(vertx);
        router.route().handler(LoggerHandler.create());
        router.route().handler(CorsHandler.create()
                .addOrigin("http://localhost:5173")
                .addOrigin("http://localhost:3000")
                .addOrigin("http://127.0.0.1:5173")
                .addOrigin("http://127.0.0.1:3000")
                .allowCredentials(true)
                .allowedMethod(io.vertx.core.http.HttpMethod.GET)
                .allowedMethod(io.vertx.core.http.HttpMethod.POST)
                .allowedMethod(io.vertx.core.http.HttpMethod.PUT)
                .allowedMethod(io.vertx.core.http.HttpMethod.PATCH)
                .allowedMethod(io.vertx.core.http.HttpMethod.DELETE)
                .allowedMethod(io.vertx.core.http.HttpMethod.OPTIONS)
                .allowedHeader("Content-Type")
                .allowedHeader("Authorization")
                .allowedHeader("X-Client"));
        router.route().handler(BodyHandler.create());

        GooberHandler handler = new GooberHandler(readRepo, writeRepo, objectMapper, meterRegistry);

        router.get("/api/goobers").handler(handler::list);
        router.get("/api/goobers/:id").handler(handler::getById);
        router.post("/api/goobers").consumes("application/json").handler(handler::create);
        router.put("/api/goobers/:id").consumes("application/json").handler(handler::update);
        router.patch("/api/goobers/:id").consumes("application/json").handler(handler::patch);
        router.delete("/api/goobers/:id").handler(handler::markForDeletion);
        router.get("/api/health").handler(handler::health);

        server.requestHandler(router).listen(config.getHttpPort(), ar -> {
            if (ar.succeeded()) {
                log.info("Goober service listening on port {}", config.getHttpPort());
            } else {
                log.error("Failed to start server", ar.cause());
                System.exit(1);
            }
        });
    }
}
