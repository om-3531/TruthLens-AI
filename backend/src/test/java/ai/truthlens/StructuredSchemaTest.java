package ai.truthlens;

import ai.truthlens.ai.StructuredSchema;
import ai.truthlens.exception.TruthLensException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StructuredSchemaTest {
    private final ObjectMapper mapper = new ObjectMapper();
    @Test
    void rejectsMissingWrongTypeAndInvalidNestedEnum() throws Exception {
        var schema = mapper.readTree("""
          {"type":"OBJECT","properties":{"claims":{"type":"ARRAY","items":{"type":"OBJECT",
            "properties":{"kind":{"type":"STRING","enum":["FACTUAL","OPINION"]}},"required":["kind"]}}},"required":["claims"]}
          """);
        assertThrows(TruthLensException.class, () -> StructuredSchema.validate(schema, mapper.readTree("{}")));
        assertThrows(TruthLensException.class, () -> StructuredSchema.validate(schema, mapper.readTree("{\"claims\":42}")));
        assertThrows(TruthLensException.class, () -> StructuredSchema.validate(schema, mapper.readTree("{\"claims\":[{\"kind\":\"UNKNOWN\"}]}")));
        assertDoesNotThrow(() -> StructuredSchema.validate(schema, mapper.readTree("{\"claims\":[{\"kind\":\"FACTUAL\"}]}")));
    }
}
