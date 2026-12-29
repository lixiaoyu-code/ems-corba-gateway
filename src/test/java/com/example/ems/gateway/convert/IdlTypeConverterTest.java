package com.example.ems.gateway.convert;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class IdlTypeConverterTest {

    private IdlTypeConverter converter;

    @BeforeEach
    void setUp() {
        converter = new IdlTypeConverter(new ObjectMapper());
    }

    // ── 基础类型 ──────────────────────────────────────────────────

    @Test
    void convertString() {
        assertEquals("hello", converter.convert("hello", String.class));
        assertEquals("42", converter.convert(42, String.class));
    }

    @Test
    void convertInt() {
        assertEquals(5, converter.convert("5", int.class));
        assertEquals(100, converter.convert(100.9, int.class)); // Number → int truncates
    }

    @Test
    void convertBoolean() {
        assertEquals(true, converter.convert("true", boolean.class));
        assertEquals(false, converter.convert(false, boolean.class));
    }

    // ── 数组（IDL sequence）─────────────────────────────────────

    /**
     * 模拟 NamingAttributes_T = NameAndStringValue_T[]
     * NameAndStringValue_T 有全参构造器 (String name, String value)
     */
    @Test
    void convertStructArray() {
        List<Map<String, Object>> input = List.of(
                Map.of("name", "MD", "value", "Huawei/NCE"),
                Map.of("name", "ME", "value", "3145892")
        );
        Object result = converter.convert(input, MockNameAndStringValue[].class);
        assertInstanceOf(MockNameAndStringValue[].class, result);
        MockNameAndStringValue[] arr = (MockNameAndStringValue[]) result;
        assertEquals(2, arr.length);
        assertEquals("MD", arr[0].name);
        assertEquals("Huawei/NCE", arr[0].value);
        assertEquals("ME", arr[1].name);
    }

    // ── IDL enum ─────────────────────────────────────────────────

    @Test
    void convertIdlEnum() {
        Object result = converter.convert("CS_AVAILABLE", MockCommunicationState.class);
        assertSame(MockCommunicationState.CS_AVAILABLE, result);
    }

    @Test
    void convertIdlEnumUnknown() {
        assertThrows(IdlTypeConverter.TypeConvertException.class,
                () -> converter.convert("INVALID_VALUE", MockCommunicationState.class));
    }

    // ── IDL struct ───────────────────────────────────────────────

    @Test
    void convertStruct() {
        Map<String, Object> input = Map.of("name", "test-name", "value", "test-value");
        Object result = converter.convert(input, MockNameAndStringValue.class);
        assertInstanceOf(MockNameAndStringValue.class, result);
        MockNameAndStringValue nsv = (MockNameAndStringValue) result;
        assertEquals("test-name", nsv.name);
        assertEquals("test-value", nsv.value);
    }

    // ── Holder（out 参数）────────────────────────────────────────

    @Test
    void holderIsSkipped() {
        // Holder 由 Dispatcher 处理；转换器遇到 Holder 类型返回 null
        Object result = converter.convert("anything", MockStringHolder.class);
        assertNull(result);
    }

    // ── Mock 类型定义（模拟 IDL 编译产物）─────────────────────────

    /** 模拟 globaldefs.NameAndStringValue_T */
    public static class MockNameAndStringValue {
        public final String name;
        public final String value;
        public MockNameAndStringValue(String name, String value) {
            this.name = name;
            this.value = value;
        }
    }

    /** 模拟 IDL enum（有 from_string 和 value() 方法） */
    public static class MockCommunicationState {
        public static final MockCommunicationState CS_AVAILABLE = new MockCommunicationState(0);
        public static final MockCommunicationState CS_UNAVAILABLE = new MockCommunicationState(1);

        private final int _value;
        private MockCommunicationState(int v) { _value = v; }

        public static MockCommunicationState from_string(String s) {
            return switch (s) {
                case "CS_AVAILABLE" -> CS_AVAILABLE;
                case "CS_UNAVAILABLE" -> CS_UNAVAILABLE;
                default -> throw new IllegalArgumentException("Unknown: " + s);
            };
        }

        public int value() { return _value; }

        @Override
        public String toString() {
            return _value == 0 ? "CS_AVAILABLE" : "CS_UNAVAILABLE";
        }
    }

    /** 模拟 Holder */
    public static class MockStringHolder {
        public String value;
    }
}
