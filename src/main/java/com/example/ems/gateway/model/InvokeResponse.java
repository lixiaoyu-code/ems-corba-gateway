package com.example.ems.gateway.model;

import java.util.Map;

public class InvokeResponse {
    private boolean success;
    private Object returnValue;
    private Map<String, Object> outParams;
    private ErrorInfo error;

    public static InvokeResponse ok(Object returnValue, Map<String, Object> outParams) {
        InvokeResponse r = new InvokeResponse();
        r.success = true;
        r.returnValue = returnValue;
        r.outParams = outParams;
        return r;
    }

    public static InvokeResponse fail(String code, String message, String detail) {
        InvokeResponse r = new InvokeResponse();
        r.success = false;
        r.error = new ErrorInfo(code, message, detail);
        return r;
    }

    public boolean isSuccess() { return success; }
    public Object getReturnValue() { return returnValue; }
    public Map<String, Object> getOutParams() { return outParams; }
    public ErrorInfo getError() { return error; }

    public static class ErrorInfo {
        private final String code;
        private final String message;
        private final String detail;

        public ErrorInfo(String code, String message, String detail) {
            this.code = code;
            this.message = message;
            this.detail = detail;
        }

        public String getCode() { return code; }
        public String getMessage() { return message; }
        public String getDetail() { return detail; }
    }
}
