package cn.iocoder.flymo.module.flymoo.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;

/** 页面整改路线（BPMN pageReworkRoute） */
@Getter
@AllArgsConstructor
public enum PageReworkRouteEnum {
    COPY("COPY", "只重做文案"),
    STILL_IMAGE_RETOUCH("STILL_IMAGE_RETOUCH", "只重做静物图修图"),
    STYLING_PLAN_REVIEW("STYLING_PLAN_REVIEW", "搭配方案审核起完整重做"),
    STILL_PHOTO("STILL_PHOTO", "返回静物拍摄"),
    STILL_PHOTO_RUNNING("STILL_PHOTO_RUNNING", "静物拍摄重做进行中（内部态）");
    private final String route;
    private final String name;

    /** 用户可选的四条路线；STILL_PHOTO_RUNNING 由 BPMN 连线置位，不可提交 */
    private static final List<String> SELECTABLE_ROUTES = Arrays.stream(values())
            .filter(item -> item != STILL_PHOTO_RUNNING)
            .map(PageReworkRouteEnum::getRoute)
            .toList();

    public static List<String> selectableRoutes() {
        return SELECTABLE_ROUTES;
    }

    public static boolean isSelectable(String route) {
        return route != null && SELECTABLE_ROUTES.contains(route);
    }

}