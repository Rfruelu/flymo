package cn.iocoder.flymo.module.flymoo.service.task.handler;

import lombok.Data;

import java.util.HashMap;
import java.util.Map;

/**
 * 决定变量写本地作用域（隔离并行/整改/支线）；跨节点共享变量写流程实例全局
 */
@Data
public class NodeVariables {

    private final Map<String, Object> global = new HashMap<>();

    private final Map<String, Object> local = new HashMap<>();

    public NodeVariables local(String k, Object v) {
        local.put(k, v);
        return this;
    }

    public NodeVariables global(String k, Object v) {
        global.put(k, v);
        return this;
    }

}