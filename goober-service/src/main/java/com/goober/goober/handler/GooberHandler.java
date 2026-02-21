package com.goober.goober.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goober.goober.repository.GooberReadRepository;
import com.goober.goober.repository.GooberWriteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.RoutingContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class GooberHandler {

    private static final Logger log = LoggerFactory.getLogger(GooberHandler.class);


    private static final String HEADER_CLIENT = "X-Client";

    private final GooberReadRepository readRepository;
    private final GooberWriteRepository writeRepository;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final Timer requestTimer;

    public GooberHandler(GooberReadRepository readRepository, GooberWriteRepository writeRepository,
                         ObjectMapper objectMapper, MeterRegistry meterRegistry) {
        this.readRepository = readRepository;
        this.writeRepository = writeRepository;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.requestTimer = Timer.builder("goober_api_request_duration_seconds")
                .description("API request duration in seconds")
                .register(meterRegistry);
    }

    private static String getSource(RoutingContext ctx) {
        String client = ctx.request().getHeader(HEADER_CLIENT);
        return "goober-ui".equalsIgnoreCase(client) ? "ui" : "api";
    }

    private void countRequest(RoutingContext ctx, String method) {
        meterRegistry.counter("goober_api_requests_total", "method", method, "source", getSource(ctx)).increment();
    }

    public void list(RoutingContext ctx) {
        Timer.Sample sample = Timer.start();
        int limit = parseInt(ctx.request().getParam("limit"), 20);
        int offset = parseInt(ctx.request().getParam("offset"), 0);
        String q = ctx.request().getParam("q");
        boolean includeDeleted = "true".equalsIgnoreCase(ctx.request().getParam("includeDeleted"));
        limit = Math.min(limit, 100);

        try {
            List<Map<String, Object>> records = readRepository.list(limit, offset, q, includeDeleted);
            countRequest(ctx, "list");
            JsonObject body = new JsonObject()
                    .put("data", toJsonArray(records))
                    .put("limit", limit)
                    .put("offset", offset);
            ctx.response().setStatusCode(200).putHeader("Content-Type", "application/json").end(body.encode());
        } catch (Exception e) {
            log.error("List failed", e);
            ctx.fail(500, e);
        } finally {
            sample.stop(requestTimer);
        }
    }

    public void getById(RoutingContext ctx) {
        Timer.Sample sample = Timer.start();
        String idStr = ctx.pathParam("id");
        try {
            UUID id = UUID.fromString(idStr);
            boolean includeDeleted = "true".equalsIgnoreCase(ctx.request().getParam("includeDeleted"));
            Map<String, Object> record = readRepository.getById(id, includeDeleted);
            countRequest(ctx, "getById");
            if (record == null) {
                ctx.response().setStatusCode(404).end();
            } else {
                ctx.response().setStatusCode(200).putHeader("Content-Type", "application/json")
                        .end(toJson(record));
            }
        } catch (IllegalArgumentException e) {
            ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                    .end(new JsonObject().put("error", "Invalid UUID").encode());
        } catch (Exception e) {
            log.error("GetById failed for id={}", idStr, e);
            ctx.fail(500, e);
        } finally {
            sample.stop(requestTimer);
        }
    }

    public void create(RoutingContext ctx) {
        Timer.Sample sample = Timer.start();
        try {
            JsonObject body = ctx.body().asJsonObject();
            if (body == null) {
                ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", "Body must be JSON").encode());
                return;
            }
            JsonObject dataJson = body.getJsonObject("data");
            if (dataJson == null) {
                ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", "Body must include \"data\" object").encode());
                return;
            }
            Map<String, Object> data = jsonToMap(dataJson);
            Map<String, Object> record = writeRepository.insert(data);
            countRequest(ctx, "create");
            ctx.response().setStatusCode(201).putHeader("Content-Type", "application/json")
                    .end(toJson(record));
            log.debug("Created record id={}", record.get("id"));
        } catch (Exception e) {
            log.error("Create failed", e);
            ctx.fail(500, e);
        } finally {
            sample.stop(requestTimer);
        }
    }

    public void update(RoutingContext ctx) {
        Timer.Sample sample = Timer.start();
        String idStr = ctx.pathParam("id");
        try {
            UUID id = UUID.fromString(idStr);
            JsonObject body = ctx.body().asJsonObject();
            if (body == null) {
                ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", "Body must be JSON").encode());
                return;
            }
            JsonObject dataJson = body.getJsonObject("data");
            if (dataJson == null) {
                ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", "Body must include \"data\" object").encode());
                return;
            }
            Map<String, Object> data = jsonToMap(dataJson);
            Map<String, Object> record = writeRepository.update(id, data);
            countRequest(ctx, "update");
            if (record == null) {
                ctx.response().setStatusCode(404).end();
            } else {
                ctx.response().setStatusCode(200).putHeader("Content-Type", "application/json")
                        .end(toJson(record));
            }
        } catch (IllegalArgumentException e) {
            ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                    .end(new JsonObject().put("error", "Invalid UUID").encode());
        } catch (Exception e) {
            log.error("Update failed for id={}", idStr, e);
            ctx.fail(500, e);
        } finally {
            sample.stop(requestTimer);
        }
    }

    public void patch(RoutingContext ctx) {
        String source = getSource(ctx);
        Timer.Sample sample = Timer.start();
        String idStr = ctx.pathParam("id");
        try {
            UUID id = UUID.fromString(idStr);
            JsonObject body = ctx.body().asJsonObject();
            if (body == null) {
                ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", "Body must be JSON").encode());
                return;
            }
            JsonObject dataJson = body.getJsonObject("data");
            if (dataJson == null) {
                ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                        .end(new JsonObject().put("error", "Body must include \"data\" object").encode());
                return;
            }
            Map<String, Object> data = jsonToMap(dataJson);
            Map<String, Object> record = writeRepository.patch(id, data);
            countRequest(ctx, "patch");
            if (record == null) {
                ctx.response().setStatusCode(404).end();
            } else {
                ctx.response().setStatusCode(200).putHeader("Content-Type", "application/json")
                        .end(toJson(record));
            }
        } catch (IllegalArgumentException e) {
            ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                    .end(new JsonObject().put("error", "Invalid UUID").encode());
        } catch (Exception e) {
            log.error("Patch failed for id={}", idStr, e);
            ctx.fail(500, e);
        } finally {
            sample.stop(requestTimer);
        }
    }

    public void markForDeletion(RoutingContext ctx) {
        Timer.Sample sample = Timer.start();
        String idStr = ctx.pathParam("id");
        try {
            UUID id = UUID.fromString(idStr);
            Map<String, Object> record = writeRepository.markForDeletion(id);
            countRequest(ctx, "markForDeletion");
            if (record == null) {
                ctx.response().setStatusCode(404).end();
            } else {
                ctx.response().setStatusCode(200).putHeader("Content-Type", "application/json")
                        .end(toJson(record));
            }
        } catch (IllegalArgumentException e) {
            ctx.response().setStatusCode(400).putHeader("Content-Type", "application/json")
                    .end(new JsonObject().put("error", "Invalid UUID").encode());
        } catch (Exception e) {
            log.error("MarkForDeletion failed for id={}", idStr, e);
            ctx.fail(500, e);
        } finally {
            sample.stop(requestTimer);
        }
    }

    public void health(RoutingContext ctx) {
        ctx.response().setStatusCode(200).putHeader("Content-Type", "application/json")
                .end(new JsonObject().put("status", "ok").encode());
    }

    private static int parseInt(String s, int def) {
        if (s == null || s.isBlank()) return def;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private Map<String, Object> jsonToMap(JsonObject json) {
        try {
            return objectMapper.readValue(json.encode(),
                    objectMapper.getTypeFactory().constructMapType(Map.class, String.class, Object.class));
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse JSON", e);
        }
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private JsonArray toJsonArray(List<Map<String, Object>> records) {
        JsonArray arr = new JsonArray();
        for (Map<String, Object> r : records) {
            arr.add(new JsonObject(toJson(r)));
        }
        return arr;
    }
}
