package com.example.ems.gateway.model;

import java.util.Map;

public class InvokeRequest {
    private String method;
    /** key = IDL 参数名，value = 该参数的 JSON 值；out 参数不传 */
    private Map<String, Object> params;
    /** iterator 场景最大轮次，默认 1 */
    private Integer maxIterations = 1;

    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public Map<String, Object> getParams() { return params; }
    public void setParams(Map<String, Object> params) { this.params = params; }
    public Integer getMaxIterations() { return maxIterations; }
    public void setMaxIterations(Integer maxIterations) { this.maxIterations = maxIterations; }
}
