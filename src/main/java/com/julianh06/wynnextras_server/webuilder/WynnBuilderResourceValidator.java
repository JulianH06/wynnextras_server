package com.julianh06.wynnextras_server.webuilder;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

@Component
public class WynnBuilderResourceValidator {
    public void validate(String resourceName, JsonNode root) throws CompatibilityValidationException {
        if (root == null || root.isNull() || root.isMissingNode()) {
            throw new CompatibilityValidationException(resourceName + " contains no JSON value");
        }

        switch (resourceName) {
            case "items" -> requireNonEmptyArrayField(root, "items", resourceName);
            case "aspects", "abilityTree" -> requireNonEmptyObject(root, resourceName);
            case "ingredients" -> requireNonEmptyArray(root, resourceName);
            case "recipes" -> requireNonEmptyArrayField(root, "recipes", resourceName);
            case "tomes" -> requireNonEmptyArrayField(root, "tomes", resourceName);
            case "encodingConstants" -> validateEncodingConstants(root);
            case "majorIds" -> requireNonEmptyObject(root, resourceName);
            default -> throw new CompatibilityValidationException("Unknown manifest resource: " + resourceName);
        }
    }

    private static void validateEncodingConstants(JsonNode root) throws CompatibilityValidationException {
        requireNonEmptyObject(root, "encodingConstants");
        JsonNode equipmentKind = root.path("EQUIPMENT_KIND");
        requireNonEmptyObject(equipmentKind, "EQUIPMENT_KIND");
        requireNonNegativeInteger(equipmentKind, "NORMAL", 15);
        requireNonNegativeInteger(equipmentKind, "CRAFTED", 15);
        requireNonNegativeInteger(equipmentKind, "CUSTOM", 15);
        requirePositiveInteger(equipmentKind, "BITLEN", 32);
        int normal = equipmentKind.path("NORMAL").intValue();
        int crafted = equipmentKind.path("CRAFTED").intValue();
        int custom = equipmentKind.path("CUSTOM").intValue();
        int kindBitLength = equipmentKind.path("BITLEN").intValue();
        if (normal == crafted || normal == custom || crafted == custom
                || normal >= (1 << Math.min(kindBitLength, 30))
                || crafted >= (1 << Math.min(kindBitLength, 30))
                || custom >= (1 << Math.min(kindBitLength, 30))) {
            throw new CompatibilityValidationException("encodingConstants EQUIPMENT_KIND values are incompatible");
        }

        requirePositiveInteger(root, "EQUIPMENT_NUM", 64);
        requirePositiveInteger(root, "ITEM_ID_BITLEN", 63);
        requirePositiveInteger(root, "POWDER_TIERS", 32);
        requirePositiveInteger(root, "POWDER_WRAPPER_BITLEN", 63);
        requirePositiveInteger(root, "POWDER_ID_BITLEN", 63);
        requirePositiveInteger(root, "TOME_NUM", 1024);
        requirePositiveInteger(root, "TOME_ID_BITLEN", 63);
        requirePositiveInteger(root, "NUM_ASPECTS", 1024);
        requirePositiveInteger(root, "ASPECT_ID_BITLEN", 63);
        requirePositiveInteger(root, "ASPECT_TIER_BITLEN", 63);
        requirePositiveInteger(root, "SP_TYPES", 64);
        requirePositiveInteger(root, "MAX_SP_BITLEN", 63);
        requirePositiveInteger(root, "MAX_LEVEL", 1000);
        requirePositiveInteger(root, "LEVEL_BITLEN", 63);
        if (root.path("EQUIPMENT_NUM").intValue() != 9) {
            throw new CompatibilityValidationException("encodingConstants EQUIPMENT_NUM must be 9");
        }
        if (root.path("SP_TYPES").intValue() != 5) {
            throw new CompatibilityValidationException("encodingConstants SP_TYPES must be 5");
        }

        JsonNode powderElements = root.path("POWDER_ELEMENTS");
        if (!powderElements.isArray() || powderElements.isEmpty() || powderElements.size() > 16) {
            throw new CompatibilityValidationException("encodingConstants POWDER_ELEMENTS must be a non-empty array");
        }
        for (JsonNode element : powderElements) {
            if (!element.isTextual() || element.textValue().isBlank() || element.textValue().length() > 16) {
                throw new CompatibilityValidationException("encodingConstants contains an invalid powder element");
            }
        }
    }

    private static void requireNonEmptyArrayField(JsonNode root, String field, String resourceName)
            throws CompatibilityValidationException {
        if (!root.isObject() || !root.path(field).isArray() || root.path(field).isEmpty()) {
            throw new CompatibilityValidationException(resourceName + " must contain a non-empty " + field + " array");
        }
    }

    private static void requireNonEmptyArray(JsonNode root, String resourceName)
            throws CompatibilityValidationException {
        if (!root.isArray() || root.isEmpty()) {
            throw new CompatibilityValidationException(resourceName + " must be a non-empty JSON array");
        }
    }

    private static void requireNonEmptyObject(JsonNode root, String resourceName)
            throws CompatibilityValidationException {
        if (!root.isObject() || root.isEmpty()) {
            throw new CompatibilityValidationException(resourceName + " must be a non-empty JSON object");
        }
    }

    private static void requirePositiveInteger(JsonNode parent, String field, int maximum)
            throws CompatibilityValidationException {
        JsonNode value = parent.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToInt()
                || value.intValue() <= 0 || value.intValue() > maximum) {
            throw new CompatibilityValidationException("encodingConstants " + field + " must be a plausible positive integer");
        }
    }

    private static void requireNonNegativeInteger(JsonNode parent, String field, int maximum)
            throws CompatibilityValidationException {
        JsonNode value = parent.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToInt()
                || value.intValue() < 0 || value.intValue() > maximum) {
            throw new CompatibilityValidationException("encodingConstants EQUIPMENT_KIND." + field
                    + " must be a plausible non-negative integer");
        }
    }
}
