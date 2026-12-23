package cn.iocoder.flymo.module.flymoo.service.task.handler;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 收集所有 NodeHandler Bean，按 nodeCode 建路由表；未命中走默认处理器
 */
@Component
public class NodeHandlerFactory {

    private final Map<String, NodeHandler> routes = new HashMap<>();

    private final DefaultNodeHandler defaultHandler;

    public NodeHandlerFactory(List<NodeHandler> handlers) {
        DefaultNodeHandler defaultHandler = null;
        for (NodeHandler h : handlers) {
            // 仅跳过默认处理器本身；继承默认处理器的 AI 节点处理器按 supportedNodeCodes 进入路由
            if (h.getClass() == DefaultNodeHandler.class) {
                defaultHandler = (DefaultNodeHandler) h;
                continue;
            }
            for (String code : h.supportedNodeCodes()) {
                routes.put(code, h);
            }
        }
        if (defaultHandler == null) {
            throw new IllegalStateException("DefaultNodeHandler bean is required");
        }
        this.defaultHandler = defaultHandler;
    }

    public NodeHandler get(String nodeCode) {
        return routes.getOrDefault(nodeCode, defaultHandler);
    }

}