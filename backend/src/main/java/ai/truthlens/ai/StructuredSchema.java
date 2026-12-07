package ai.truthlens.ai;

import ai.truthlens.exception.DomainExceptions;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;

/** Converts the pipeline's schema subset to Groq strict mode and validates the same subset locally. */
public final class StructuredSchema {
    private StructuredSchema() {}

    public static ObjectNode forGroq(JsonNode original, ObjectMapper mapper) {
        ObjectNode copy = ((ObjectNode) original).deepCopy();
        normalize(copy, mapper);
        return copy;
    }

    private static void normalize(ObjectNode schema, ObjectMapper mapper) {
        if (schema.has("type")) schema.put("type", schema.path("type").asText().toLowerCase(Locale.ROOT));
        if (schema.path("properties").isObject()) {
            ObjectNode properties = (ObjectNode) schema.path("properties");
            Set<String> originallyRequired = new HashSet<>();
            schema.path("required").forEach(n -> originallyRequired.add(n.asText()));
            ArrayNode required = mapper.createArrayNode();
            properties.fields().forEachRemaining(entry -> {
                String name = entry.getKey();
                ObjectNode child = (ObjectNode) entry.getValue();
                normalize(child, mapper);
                if (!originallyRequired.contains(name)) {
                    ObjectNode nullable = mapper.createObjectNode();
                    nullable.putArray("anyOf").add(child.deepCopy()).addObject().put("type", "null");
                    properties.set(name, nullable);
                }
                required.add(name);
            });
            schema.set("required", required);
            schema.put("additionalProperties", false);
        }
        if (schema.path("items").isObject()) normalize((ObjectNode) schema.path("items"), mapper);
    }

    public static void validate(JsonNode schema, JsonNode value) {
        if (schema == null || value == null) throw DomainExceptions.externalFailure("Structured response is missing");
        if (schema.has("enum")) {
            boolean matches = false;
            for (JsonNode candidate : schema.path("enum")) if (candidate.equals(value)) matches = true;
            if (!matches) throw DomainExceptions.externalFailure("Structured response contains an invalid enum value");
        }
        String type = schema.path("type").asText("").toLowerCase(Locale.ROOT);
        boolean valid = switch (type) {
            case "object" -> value.isObject(); case "array" -> value.isArray();
            case "string" -> value.isTextual(); case "integer" -> value.isIntegralNumber();
            case "number" -> value.isNumber(); case "boolean" -> value.isBoolean();
            case "null" -> value.isNull(); case "" -> true; default -> false;
        };
        if (!valid) throw DomainExceptions.externalFailure("Structured response has an invalid field type");
        if (value.isObject()) {
            for (JsonNode key : schema.path("required"))
                if (!value.hasNonNull(key.asText())) throw DomainExceptions.externalFailure("Structured response is missing a required field");
            schema.path("properties").fields().forEachRemaining(entry -> {
                JsonNode child = value.get(entry.getKey());
                if (child != null && !child.isNull()) validate(entry.getValue(), child);
            });
        }
        if (value.isArray() && schema.has("items")) for (JsonNode child : value) validate(schema.get("items"), child);
    }
}
