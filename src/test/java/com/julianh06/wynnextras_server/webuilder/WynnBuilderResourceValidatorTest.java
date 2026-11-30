package com.julianh06.wynnextras_server.webuilder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WynnBuilderResourceValidatorTest {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final WynnBuilderResourceValidator validator = new WynnBuilderResourceValidator();

    @Test
    void acceptsCompatibleEncodingConstants() throws Exception {
        assertDoesNotThrow(() -> validator.validate("encodingConstants", validEncodingConstants()));
    }

    @Test
    void rejectsMissingOrStructurallyIncompatibleEncodingConstants() throws Exception {
        JsonNode missingField = validEncodingConstants();
        ((com.fasterxml.jackson.databind.node.ObjectNode) missingField).remove("ITEM_ID_BITLEN");
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validate("encodingConstants", missingField));

        JsonNode incompatibleEquipmentCount = validEncodingConstants();
        ((com.fasterxml.jackson.databind.node.ObjectNode) incompatibleEquipmentCount).put("EQUIPMENT_NUM", 10);
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validate("encodingConstants", incompatibleEquipmentCount));

        JsonNode implausibleBitLength = validEncodingConstants();
        ((com.fasterxml.jackson.databind.node.ObjectNode) implausibleBitLength).put("ITEM_ID_BITLEN", 1024);
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validate("encodingConstants", implausibleBitLength));
    }

    @Test
    void rejectsEmptyCoarseResourceRoots() throws Exception {
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validate("items", objectMapper.readTree("{\"items\":[]}")));
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validate("ingredients", objectMapper.readTree("[]")));
        assertThrows(CompatibilityValidationException.class,
                () -> validator.validate("aspects", objectMapper.readTree("{}")));
    }

    private JsonNode validEncodingConstants() throws Exception {
        return objectMapper.readTree("""
                {
                  "EQUIPMENT_KIND":{"NORMAL":0,"CRAFTED":1,"CUSTOM":2,"BITLEN":2},
                  "EQUIPMENT_NUM":9,
                  "ITEM_ID_BITLEN":13,
                  "POWDER_ELEMENTS":["E","T","W","F","A"],
                  "POWDER_TIERS":7,
                  "POWDER_WRAPPER_BITLEN":2,
                  "POWDER_ID_BITLEN":6,
                  "TOME_NUM":14,
                  "TOME_ID_BITLEN":8,
                  "NUM_ASPECTS":5,
                  "ASPECT_ID_BITLEN":5,
                  "ASPECT_TIER_BITLEN":2,
                  "SP_TYPES":5,
                  "MAX_SP_BITLEN":12,
                  "MAX_LEVEL":121,
                  "LEVEL_BITLEN":7
                }
                """);
    }
}
