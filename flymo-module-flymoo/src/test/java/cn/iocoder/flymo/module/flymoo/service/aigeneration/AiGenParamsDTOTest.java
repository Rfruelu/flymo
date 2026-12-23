package cn.iocoder.flymo.module.flymoo.service.aigeneration;

import cn.iocoder.flymo.framework.common.util.json.JsonUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.aigeneration.vo.AiGenParamsDTO;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiGenParamsDTO} 字段携带追踪与未声明字段捕获测试（工单 030）。
 */
public class AiGenParamsDTOTest {

    @Test
    public void testParseJson_tracksProvidedFieldsAndUnknownFields() {
        AiGenParamsDTO params = JsonUtils.parseObject(
                "{\"sizeTier\":\"1K\",\"count\":2,\"foo\":\"bar\",\"nested\":{\"a\":1}}", AiGenParamsDTO.class);

        assertEquals("1K", params.getSizeTier());
        assertEquals(2, params.getCount());
        assertTrue(params.getProvidedFields().contains("sizeTier"));
        assertTrue(params.getProvidedFields().contains("count"));
        assertFalse(params.getProvidedFields().contains("ratio"));
        assertEquals(Map.of("foo", "bar", "nested", Map.of("a", 1)), params.getUndeclaredFields());
        Map<String, Object> values = params.collectProvidedValues();
        assertEquals(2, values.get("count"));
        assertEquals("bar", values.get("foo"));
        assertFalse(values.containsKey("ratio"));
    }

    @Test
    public void testParseJson_omittedCountStaysNullAndNotProvided() {
        AiGenParamsDTO params = JsonUtils.parseObject("{\"ratio\":\"16:9\"}", AiGenParamsDTO.class);

        assertNull(params.getCount());
        assertEquals(java.util.Set.of("ratio"), params.getProvidedFields());
        assertEquals(java.util.Map.of("ratio", "16:9"), params.collectProvidedValues());
    }

    @Test
    public void testSerialize_excludesTrackingAndUnknownFields() {
        AiGenParamsDTO params = JsonUtils.parseObject(
                "{\"sizeTier\":\"1K\",\"foo\":\"bar\"}", AiGenParamsDTO.class);

        String json = JsonUtils.toJsonString(params);

        assertTrue(json.contains("\"sizeTier\":\"1K\""));
        assertFalse(json.contains("providedFields"));
        assertFalse(json.contains("undeclaredFields"));
        assertFalse(json.contains("foo"));
    }

    @Test
    public void testNormalizeCount_doesNotMarkProvided() {
        AiGenParamsDTO params = new AiGenParamsDTO();
        params.setRatio("16:9");

        params.normalizeCount(1);

        assertEquals(1, params.getCount());
        assertFalse(params.getProvidedFields().contains("count"));
        assertFalse(params.collectProvidedValues().containsKey("count"));
    }

    @Test
    public void testCopyTrackingFrom_preservesProvidedAndUnknownFields() {
        AiGenParamsDTO source = JsonUtils.parseObject(
                "{\"ratio\":\"16:9\",\"bogus\":1}", AiGenParamsDTO.class);
        AiGenParamsDTO copy = new AiGenParamsDTO();
        copy.setRatio(source.getRatio());
        copy.setDurationSeconds(5);

        copy.copyTrackingFrom(source);

        assertEquals(java.util.Set.of("ratio"), copy.getProvidedFields());
        assertEquals(1, copy.getUndeclaredFields().get("bogus"));
        Map<String, Object> values = copy.collectProvidedValues();
        assertEquals("16:9", values.get("ratio"));
        assertFalse(values.containsKey("durationSeconds"));
        assertTrue(values.containsKey("bogus"));
    }


    @Test
    public void testParseJson_newGenerationAndEditFieldsTracked() {
        AiGenParamsDTO params = JsonUtils.parseObject("{\"negativePrompt\":\"blurry\",\"seed\":7,"
                + "\"function\":\"description_edit\",\"baseImageUrl\":\"https://x/a.png\","
                + "\"maskImageUrl\":\"https://x/m.png\",\"n\":2,\"strength\":0.5,"
                + "\"refRoles\":[\"first_frame\",\"last_frame\"]}", AiGenParamsDTO.class);

        assertTrue(params.getProvidedFields().containsAll(java.util.Set.of(
                "negativePrompt", "seed", "function", "baseImageUrl", "maskImageUrl", "n", "strength", "refRoles")));
        Map<String, Object> values = params.collectProvidedValues();
        assertEquals("blurry", values.get("negativePrompt"));
        assertEquals(7, values.get("seed"));
        assertEquals("description_edit", values.get("function"));
        assertEquals("https://x/a.png", values.get("baseImageUrl"));
        assertEquals("https://x/m.png", values.get("maskImageUrl"));
        assertEquals(2, values.get("n"));
        assertEquals(0.5, values.get("strength"));
        assertEquals(java.util.List.of("first_frame", "last_frame"), values.get("refRoles"));
    }

    @Test
    public void testRefRolesSetter_defensiveCopyAndTracked() {
        AiGenParamsDTO params = new AiGenParamsDTO();
        java.util.ArrayList<String> roles = new java.util.ArrayList<>(java.util.List.of("first_frame"));
        params.setRefRoles(roles);
        roles.add("last_frame");

        assertEquals(java.util.List.of("first_frame"), params.getRefRoles());
        assertTrue(params.getProvidedFields().contains("refRoles"));
    }
}
