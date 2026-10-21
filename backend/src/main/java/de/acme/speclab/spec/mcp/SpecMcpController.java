package de.acme.speclab.spec.mcp;

import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.spec.application.SpecExportService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lesender MCP-Server (Streamable HTTP, eine JSON-Antwort je Anfrage). Liest dieselben Pakete wie der Export.
 * Zugriff nur mit API-Token, Scope spec:export; Regel in SecurityConfig.
 */
@RestController
class SpecMcpController {
    private static final String PROTOCOL = "2025-06-18";
    private static final String URI_PREFIX = "speclab://spec/";
    private static final int INVALID_PARAMS = -32602;
    private static final int METHOD_NOT_FOUND = -32601;
    private static final int NOT_FOUND_OR_DENIED = -32002;

    private final SpecExportService export;
    private final JsonMapper json;

    SpecMcpController(SpecExportService export, JsonMapper json) {
        this.export = export; this.json = json;
    }

    private static final class RpcException extends RuntimeException {
        final int code;
        RpcException(int code, String message) { super(message); this.code = code; }
    }

    @PostMapping(path = "/mcp", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<JsonNode> rpc(@RequestBody JsonNode req) {
        String method = req.path("method").asString("");
        if (method.startsWith("notifications/")) {
            return ResponseEntity.accepted().build();
        }
        ObjectNode out = json.createObjectNode().put("jsonrpc", "2.0");
        JsonNode id = req.get("id");
        if (id != null) out.set("id", id);
        try {
            ApiClientContext client = ApiClientContext.current()
                    .orElseThrow(() -> new AccessDeniedException("Der MCP-Zugriff braucht ein API-Token mit spec:export."));
            out.set("result", dispatch(method, req.path("params"), client));
        } catch (RpcException e) {
            out.set("error", error(e.code, e.getMessage()));
        } catch (NotFoundException | AccessDeniedException e) {
            out.set("error", error(NOT_FOUND_OR_DENIED, e.getMessage()));
        }
        return ResponseEntity.ok(out);
    }

    private JsonNode dispatch(String method, JsonNode params, ApiClientContext client) {
        return switch (method) {
            case "initialize" -> initialize();
            case "ping" -> json.createObjectNode();
            case "tools/list" -> toolsList();
            case "tools/call" -> toolsCall(params, client);
            case "resources/list" -> resourcesList(client);
            case "resources/read" -> resourcesRead(params, client);
            default -> throw new RpcException(METHOD_NOT_FOUND, "Unbekannte Methode: " + method);
        };
    }

    private JsonNode initialize() {
        ObjectNode r = json.createObjectNode().put("protocolVersion", PROTOCOL);
        ObjectNode caps = r.putObject("capabilities");
        caps.putObject("tools");
        caps.putObject("resources");
        r.putObject("serverInfo").put("name", "speclab").put("version", "1");
        return r;
    }

    private JsonNode toolsList() {
        ObjectNode r = json.createObjectNode();
        ArrayNode tools = r.putArray("tools");
        ObjectNode search = tools.addObject().put("name", "search_specs")
                .put("description", "Sucht in den freigegebenen Spec-Paketen des Projekts.");
        search.putObject("inputSchema").put("type", "object").putObject("properties").putObject("query").put("type", "string");
        ObjectNode get = tools.addObject().put("name", "get_spec")
                .put("description", "Liefert das Spec-Paket einer Version.");
        get.putObject("inputSchema").put("type", "object").putObject("properties").putObject("versionId").put("type", "string");
        return r;
    }

    private JsonNode toolsCall(JsonNode params, ApiClientContext client) {
        String name = params.path("name").asString("");
        JsonNode args = params.path("arguments");
        String text = switch (name) {
            case "search_specs" -> search(args.path("query").asString("").trim(), client);
            case "get_spec" -> export.render(versionId(args.path("versionId")), client);
            default -> throw new RpcException(INVALID_PARAMS, "Unbekanntes Werkzeug: " + name);
        };
        return textResult(text);
    }

    private String search(String query, ApiClientContext client) {
        if (query.isEmpty()) throw new RpcException(INVALID_PARAMS, "Ein Suchbegriff ist nötig.");
        StringBuilder hits = new StringBuilder();
        for (UUID vid : export.exportableFor(client)) {
            String pkg = export.render(vid, client);
            if (pkg.toLowerCase().contains(query.toLowerCase())) {
                hits.append(vid).append(" | ").append(pkg.lines().findFirst().orElse("")).append("\n");
            }
        }
        return hits.isEmpty() ? "Keine Treffer." : hits.toString();
    }

    private JsonNode resourcesList(ApiClientContext client) {
        ObjectNode r = json.createObjectNode();
        ArrayNode resources = r.putArray("resources");
        for (UUID vid : export.exportableFor(client)) {
            resources.addObject().put("uri", URI_PREFIX + vid).put("name", "Spec " + vid).put("mimeType", "text/markdown");
        }
        return r;
    }

    private JsonNode resourcesRead(JsonNode params, ApiClientContext client) {
        String uri = params.path("uri").asString("");
        if (!uri.startsWith(URI_PREFIX)) throw new RpcException(INVALID_PARAMS, "Unbekannte Ressource: " + uri);
        UUID vid = versionId(json.getNodeFactory().stringNode(uri.substring(URI_PREFIX.length())));
        ObjectNode r = json.createObjectNode();
        r.putArray("contents").addObject().put("uri", uri).put("mimeType", "text/markdown")
                .put("text", export.render(vid, client));
        return r;
    }

    private static UUID versionId(JsonNode node) {
        try {
            return UUID.fromString(node.asString(""));
        } catch (IllegalArgumentException e) {
            throw new RpcException(INVALID_PARAMS, "Ungültige Versions-ID.");
        }
    }

    private JsonNode textResult(String text) {
        ObjectNode r = json.createObjectNode();
        r.putArray("content").addObject().put("type", "text").put("text", text);
        return r;
    }

    private JsonNode error(int code, String message) {
        return json.createObjectNode().put("code", code).put("message", message);
    }
}
