package cn.iocoder.flymo.module.flymoo.service.aigeneration.capability;

import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapability.ParamSpec;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum.DOU_BAO;
import static cn.iocoder.flymo.module.ai.enums.model.AiPlatformEnum.TONG_YI;

/**
 * 模型能力矩阵（工单 030）：万相文生图 / 万相 imageedit / Seedance（首尾帧+参考图）/ 百炼视频。
 *
 * <p>每条能力逐项注明官方文档来源与核实日期（2026-12-18）。未列入矩阵的模型或参数一律在前置校验拒绝，
 * 后续 DTO / 适配器 / 前端扩展必须先在此登记并核实官方文档。</p>
 */
@Component
public class ModelCapabilityMatrix {

    public static final String VERIFIED_DATE = "2026-12-18";

    private static final String DOC_WANX_T2I = "https://help.aliyun.com/zh/model-studio/text-to-image-v2-api-reference";
    private static final String DOC_WANX_IMAGE_EDIT = "https://help.aliyun.com/zh/model-studio/wanx-image-edit-api-reference";
    private static final String DOC_WAN27_T2V = "https://help.aliyun.com/zh/model-studio/text-to-video-api-reference";
    private static final String DOC_WAN27_I2V = "https://help.aliyun.com/zh/model-studio/image-to-video-general-api-reference";
    private static final String DOC_WAN_VIDEO_MODELS = "https://help.aliyun.com/zh/model-studio/video-generate-edit-model/";
    private static final String DOC_SEEDANCE_TASK = "https://docs.volcengine.com/docs/ark/create-video-generation-task-api?lang=zh";

    private static final List<String> WANX_T2I_PREFIXES = List.of("wanx2.1-t2i");
    private static final List<String> WANX_IMAGE_EDIT_PREFIXES = List.of("wanx2.1-imageedit");
    private static final List<String> SEEDANCE_25_PREFIXES = List.of(
            "doubao-seedance-2-5", "doubao-seedance-2.5", "seedance-2-5", "seedance-2.5");
    private static final List<String> SEEDANCE_20_PREFIXES = List.of(
            "doubao-seedance-2-0", "doubao-seedance-2.0", "seedance-2-0", "seedance-2.0");
    private static final List<String> WAN27_T2V_PREFIXES = List.of("wan2.7-t2v");
    private static final List<String> WAN27_I2V_PREFIXES = List.of("wan2.7-i2v");

    private static final String TONG_YI_PROVIDER = TONG_YI.getPlatform();
    private static final String DOU_BAO_PROVIDER = DOU_BAO.getPlatform();

    private static final List<String> WANX_RATIOS = List.of("1:1", "3:4", "4:3", "16:9", "9:16");
    private static final List<String> WAN27_RATIOS = List.of("16:9", "9:16", "1:1", "4:3", "3:4");
    private static final List<String> SEEDANCE_RATIOS = List.of("16:9", "4:3", "1:1", "3:4", "9:16", "21:9", "adaptive");
    private static final List<String> WANX_TIERS = List.of("1K", "2K", "4K");
    private static final List<String> IMAGE_EDIT_FUNCTIONS = List.of(
            "stylization_all", "stylization_local", "description_edit", "description_edit_with_mask",
            "remove_watermark", "expand", "super_resolution", "colorization", "doodle", "control_cartoon_feature");
    private static final List<String> BOOLEAN_VALUES = List.of("true", "false");

    private final List<ModelCapability> capabilities;
    private final Map<String, ModelCapability> capabilityById;

    public ModelCapabilityMatrix() {
        List<ModelCapability> list = new ArrayList<>();
        list.add(wanxT2I());
        list.add(wanxImageEdit());
        list.add(seedance25T2V());
        list.add(seedance25FirstFrame());
        list.add(seedance25FirstLastFrame());
        list.add(seedance25Reference());
        list.add(seedance20T2V());
        list.add(seedance20FirstFrame());
        list.add(seedance20FirstLastFrame());
        list.add(seedance20Reference());
        list.add(bailianWan27T2V());
        list.add(bailianWan27I2V());
        this.capabilities = Collections.unmodifiableList(list);
        Map<String, ModelCapability> index = new LinkedHashMap<>();
        for (ModelCapability capability : list) {
            index.put(capability.id(), capability);
        }
        this.capabilityById = Collections.unmodifiableMap(index);
    }

    public List<ModelCapability> all() {
        return capabilities;
    }

    public ModelCapability byId(String id) {
        return capabilityById.get(id);
    }

    /**
     * 图片生成模型（万相文生图）解析；imageedit 不作为生成模型，返回 null。
     */
    public ModelCapability resolveImageGeneration(String modelCode) {
        return matchesAnyPrefix(modelCode, WANX_T2I_PREFIXES) ? byId("WANX_21_T2I") : null;
    }

    /**
     * 万相 imageedit 能力解析（换色/局部重绘/超分等，供 035 编辑能力接入与超分模型使用）。
     */
    public ModelCapability resolveImageEdit(String modelCode) {
        return matchesAnyPrefix(modelCode, WANX_IMAGE_EDIT_PREFIXES) ? byId("WANX_21_IMAGE_EDIT") : null;
    }

    /**
     * 视频生成能力解析：按官方模型族与参考图数量（0=文生、1=首帧、2=首尾帧）选择能力；
     * 多参考图（参考图角色）当前请求契约无法声明角色，返回 null 由调用方拒绝，矩阵中保留元数据供 035 接入。
     */
    public ModelCapability resolveVideoGeneration(String modelCode, int refCount) {
        return resolveVideoGeneration(modelCode, refCount, List.of());
    }

    /**
     * 视频生成能力解析（035）：显式角色优先：首帧/首尾帧按固定角色组合路由，其余参考图/视频/音频角色
     * 路由到全模态参考能力；未声明角色时保留首帧/尾帧位置回退（>2 拒绝）。
     */
    public ModelCapability resolveVideoGeneration(String modelCode, int refCount, List<String> roles) {
        List<String> explicit = roles == null ? List.of() : roles;
        if (matchesAnyPrefix(modelCode, SEEDANCE_25_PREFIXES)) {
            return resolveSeedance(modelCode, refCount, explicit, "SEEDANCE_25_T2V",
                    "SEEDANCE_25_FIRST_FRAME", "SEEDANCE_25_FIRST_LAST_FRAME");
        }
        if (matchesAnyPrefix(modelCode, SEEDANCE_20_PREFIXES)) {
            return resolveSeedance(modelCode, refCount, explicit, "SEEDANCE_20_T2V",
                    "SEEDANCE_20_FIRST_FRAME", "SEEDANCE_20_FIRST_LAST_FRAME");
        }
        if (matchesAnyPrefix(modelCode, WAN27_T2V_PREFIXES)) {
            return byId("BAILIAN_WAN27_T2V");
        }
        if (matchesAnyPrefix(modelCode, WAN27_I2V_PREFIXES)) {
            return byId("BAILIAN_WAN27_I2V");
        }
        return null;
    }

    private ModelCapability resolveSeedance(String modelCode, int refCount, List<String> roles,
                                            String t2vId, String firstFrameId, String firstLastFrameId) {
        if (refCount == 0) {
            return byId(t2vId);
        }
        if (!roles.isEmpty()) {
            if (roles.size() == 1 && "first_frame".equals(roles.get(0))) {
                return byId(firstFrameId);
            }
            if (roles.size() == 2 && new java.util.HashSet<>(roles).equals(
                    java.util.Set.of("first_frame", "last_frame"))) {
                return byId(firstLastFrameId);
            }
            return resolveVideoReference(modelCode);
        }
        return switch (refCount) {
            case 1 -> byId(firstFrameId);
            case 2 -> byId(firstLastFrameId);
            default -> null;
        };
    }

    /**
     * 模型支持的参考素材角色（按能力矩阵声明顺序去重合并），供前端角色选择与 getCapability 下发。
     */
    public List<ModelCapability.RefRoleSpec> supportedRefRoles(String modelCode) {
        if (modelCode == null) {
            return List.of();
        }
        Map<String, ModelCapability.RefRoleSpec> result = new LinkedHashMap<>();
        for (ModelCapability capability : capabilities) {
            if (!matchesAnyPrefix(modelCode, capability.modelCodePrefixes())) {
                continue;
            }
            for (ModelCapability.RefRoleSpec role : capability.refRoles()) {
                result.putIfAbsent(role.role(), role);
            }
        }
        return new ArrayList<>(result.values());
    }

    /**
     * Seedance 全模态参考生视频能力（参考图/视频/音频角色上限，供 035 及矩阵校验测试使用）。
     */
    public ModelCapability resolveVideoReference(String modelCode) {
        if (matchesAnyPrefix(modelCode, SEEDANCE_25_PREFIXES)) {
            return byId("SEEDANCE_25_REFERENCE");
        }
        if (matchesAnyPrefix(modelCode, SEEDANCE_20_PREFIXES)) {
            return byId("SEEDANCE_20_REFERENCE");
        }
        return null;
    }

    private static boolean matchesAnyPrefix(String modelCode, List<String> prefixes) {
        if (modelCode == null) {
            return false;
        }
        return prefixes.stream().anyMatch(modelCode::startsWith);
    }

    // ========== 万相文生图 ==========

    private ModelCapability wanxT2I() {
        Map<String, ParamSpec> requestParams = params(
                spec("sizeTier", "string", false, WANX_TIERS, null, null, null, "1K", true,
                        "档位 1K/2K/4K；与 ratio 计算 width/height，4K 由超分补足（档位仅供 flymoo 计算原生尺寸与超分倍数）"),
                spec("ratio", "string", false, WANX_RATIOS, null, null, null, "1:1", true,
                        "比例；与 sizeTier 计算 width/height"),
                spec("count", "int", false, null, 1d, 4d, null, "1", true,
                        "生成张数，对应官方 parameters.n（1~4，官方默认 4；flymoo 缺省 1）"),
                spec("negativePrompt", "string", false, null, null, null, 500, null, true,
                        "反向提示词 ≤500 字符，对应官方 input.negative_prompt"),
                spec("seed", "int", false, null, 0d, 2147483647d, null, null, true,
                        "随机种子 [0,2147483647]，对应官方 parameters.seed"));
        Map<String, ParamSpec> providerParams = params(
                spec("model", "string", true, null, null, null, null, "ai_model.model", true, "万相文生图模型 ID（如 wanx2.1-t2i-plus）"),
                spec("input.prompt", "string", true, null, null, null, 500, null, true, "正向提示词，≤500 字符（wan2.2/2.1）"),
                spec("input.negative_prompt", "string", false, null, null, null, 500, null, true, "反向提示词，≤500 字符"),
                spec("parameters.size", "string", false, null, null, null, null, "1024*1024", false, "输出尺寸 <宽>*<高>；宽/高 [512,1440] 且面积 ≤1440*1440；与 width/height 二选一"),
                spec("parameters.width", "int", false, null, 512d, 1440d, null, null, true, "输出宽度；由 sizeTier+ratio 计算，官方范围 [512,1440]"),
                spec("parameters.height", "int", false, null, 512d, 1440d, null, null, true, "输出高度；由 sizeTier+ratio 计算，官方范围 [512,1440]"),
                spec("parameters.n", "int", false, null, 1d, 4d, null, "4", true, "生成张数 1~4，官方默认 4"),
                spec("parameters.seed", "int", false, null, 0d, 2147483647d, null, null, true, "随机种子 [0,2147483647]"),
                spec("parameters.prompt_extend", "boolean", false, null, null, null, null, "true", false, "智能改写开关（未在 DTO 暴露）"),
                spec("parameters.watermark", "boolean", false, null, null, null, null, "false", false, "水印开关（未在 DTO 暴露）"));
        return new ModelCapability(
                "WANX_21_T2I", "万相文生图（wanx2.1-t2i）", TONG_YI_PROVIDER, ModelCapability.Kind.IMAGE_T2I,
                WANX_T2I_PREFIXES, requestParams, providerParams,
                List.of(), List.of(List.of()), null,
                List.of("parameters.size 与 parameters.width/height 二选一（flymoo 仅下发 width/height）",
                        "官方无参考图输入：请求不声明参考图角色（refMaterialIds 不进入上游请求）"),
                true, 500, DOC_WANX_T2I, VERIFIED_DATE);
    }

    // ========== 万相 imageedit ==========

    private ModelCapability wanxImageEdit() {
        Map<String, ParamSpec> requestParams = params(
                spec("function", "string", true, IMAGE_EDIT_FUNCTIONS, null, null, null, null, true,
                        "编辑功能（必填）；换色/局部改色可用 stylization_all、stylization_local 或 description_edit"),
                spec("baseImageUrl", "string", true, null, null, null, null, null, true,
                        "原图 URL；JPG/JPEG/PNG/BMP/TIFF/WEBP，宽高 [512,4096]，≤10MB，URL 不含中文且不能是 base64 data"),
                new ParamSpec("maskImageUrl", "string", false, null, null, null, null, null, true,
                        "function", List.of("description_edit_with_mask"),
                        "function", List.of("description_edit_with_mask"),
                        "局部重绘蒙版 URL（仅 description_edit_with_mask 必填且仅该功能允许）；与原图同分辨率，[512,4096]，白色=编辑/黑色=不变，≤10MB"),
                spec("n", "int", false, null, 1d, 4d, null, "1", true, "生成张数 1~4，默认 1"),
                spec("seed", "int", false, null, 0d, 2147483647d, null, null, true, "随机种子 [0,2147483647]"),
                spec("watermark", "boolean", false, null, null, null, null, "false", false, "水印开关（未在 DTO 暴露）"),
                specWhen("strength", "double", false, null, 0d, 1d, null, "0.5", true,
                        null, null, "function", List.of("stylization_all", "description_edit"),
                        "重绘强度 [0.0,1.0]，仅 stylization_all/description_edit 可用"),
                specWhen("topScale", "double", false, null, 1d, 2d, null, "1.0", true,
                        null, null, "function", List.of("expand"), "顶部扩图比例 [1.0,2.0]，仅 expand 可用"),
                specWhen("bottomScale", "double", false, null, 1d, 2d, null, "1.0", true,
                        null, null, "function", List.of("expand"), "底部扩图比例 [1.0,2.0]，仅 expand 可用"),
                specWhen("leftScale", "double", false, null, 1d, 2d, null, "1.0", true,
                        null, null, "function", List.of("expand"), "左侧扩图比例 [1.0,2.0]，仅 expand 可用"),
                specWhen("rightScale", "double", false, null, 1d, 2d, null, "1.0", true,
                        null, null, "function", List.of("expand"), "右侧扩图比例 [1.0,2.0]，仅 expand 可用"),
                specWhen("upscaleFactor", "int", false, null, 1d, 4d, null, "1", true,
                        null, null, "function", List.of("super_resolution"), "超分倍数 1~4，仅 super_resolution 可用"),
                specWhen("isSketch", "boolean", false, null, null, null, null, "false", true,
                        null, null, "function", List.of("doodle"), "涂鸦开关，仅 doodle 可用"));
        Map<String, ParamSpec> providerParams = params(
                spec("model", "string", true, null, null, null, null, "wanx2.1-imageedit", true, "万相通用图像编辑模型 ID"),
                spec("input.function", "string", true, IMAGE_EDIT_FUNCTIONS, null, null, null, null, true, "编辑功能枚举"),
                spec("input.prompt", "string", true, null, null, null, 800, null, true, "编辑指令提示词，≤800 字符"),
                spec("input.base_image_url", "string", true, null, null, null, null, null, true, "原图 URL（约束同 baseImageUrl）"),
                spec("input.mask_image_url", "string", false, null, null, null, null, null, true,
                        "局部重绘蒙版 URL（仅 description_edit_with_mask 使用）"),
                spec("parameters.n", "int", false, null, 1d, 4d, null, "1", true, "生成张数 1~4，默认 1"),
                spec("parameters.seed", "int", false, null, 0d, 2147483647d, null, null, true, "随机种子"),
                spec("parameters.watermark", "boolean", false, null, null, null, null, "false", false, "水印开关"),
                spec("parameters.strength", "double", false, null, 0d, 1d, null, "0.5", true, "重绘强度，仅 stylization_all/description_edit"),
                spec("parameters.top_scale/bottom_scale/left_scale/right_scale", "double", false, null, 1d, 2d, null, "1.0", true,
                        "扩图比例，仅 expand"),
                spec("parameters.upscale_factor", "int", false, null, 1d, 4d, null, "1", true, "超分倍数，仅 super_resolution"),
                spec("parameters.is_sketch", "boolean", false, null, null, null, null, "false", true, "涂鸦开关，仅 doodle"));
        return new ModelCapability(
                "WANX_21_IMAGE_EDIT", "万相通用图像编辑（wanx2.1-imageedit）", TONG_YI_PROVIDER, ModelCapability.Kind.IMAGE_EDIT,
                WANX_IMAGE_EDIT_PREFIXES, requestParams, providerParams,
                List.of(), List.of(List.of()), null,
                List.of("function 决定互斥参数：maskImageUrl 仅 description_edit_with_mask 必填；strength 仅 stylization_all/description_edit；"
                        + "topScale/bottomScale/leftScale/rightScale 仅 expand；upscaleFactor 仅 super_resolution；isSketch 仅 doodle",
                        "base_image_url 与 mask_image_url 为协议输入字段，无参考图 role 数组（原图/蒙版约束见字段说明）"),
                true, 800, DOC_WANX_IMAGE_EDIT, VERIFIED_DATE);
    }

    // ========== Seedance 2.5 ==========

    private ModelCapability seedance25T2V() {
        return seedanceCapability("SEEDANCE_25_T2V", "Seedance 2.5 文生视频",
                ModelCapability.Kind.VIDEO_T2V, SEEDANCE_25_PREFIXES, true,
                SEEDANCE_RATIOS, List.of(), List.of(List.of()), null,
                "官方 Seedance-2.5：参考图 0~30、参考视频 0~10、参考音频 0~10（2.5-flash 为 10/5/5）；"
                        + "首帧/首尾帧任务 ratio 只能 adaptive，文生视频可用全部比例");
    }

    private ModelCapability seedance25FirstFrame() {
        return seedanceCapability("SEEDANCE_25_FIRST_FRAME", "Seedance 2.5 图生视频-首帧",
                ModelCapability.Kind.VIDEO_I2V, SEEDANCE_25_PREFIXES, true,
                List.of("adaptive"), List.of(seedanceImageRole("first_frame", "content[].image_url (role=first_frame)")),
                List.of(List.of("first_frame")), null,
                "官方 Seedance-2.5 首帧任务：ratio 必须为 adaptive；首帧 image_url role=first_frame");
    }

    private ModelCapability seedance25FirstLastFrame() {
        return seedanceCapability("SEEDANCE_25_FIRST_LAST_FRAME", "Seedance 2.5 图生视频-首尾帧",
                ModelCapability.Kind.VIDEO_I2V, SEEDANCE_25_PREFIXES, true,
                List.of("adaptive"),
                List.of(seedanceImageRole("first_frame", "content[].image_url (role=first_frame)"),
                        seedanceImageRole("last_frame", "content[].image_url (role=last_frame)")),
                List.of(List.of("first_frame", "last_frame")), null,
                "官方 Seedance-2.5 首尾帧任务：需 2 个 image_url，role 必须显式 first_frame + last_frame；"
                        + "ratio 必须 adaptive；宽高比不同时以首帧为准、尾帧自动裁剪；允许首尾为同一张图");
    }

    private ModelCapability seedance25Reference() {
        List<ModelCapability.RefRoleSpec> roles = List.of(
                role("reference_image", "content[].image_url (role=reference_image)", 30, "参考图 0~30 张（2.5-flash 0~10）", true),
                role("reference_video", "content[].video_url (role=reference_video)", 10, "参考视频 0~10 个（2.5-flash 0~5）", true),
                role("reference_audio", "content[].audio_url (role=reference_audio)", 10, "参考音频 0~10 个（2.5-flash 0~5），支持纯音频输入", true));
        return seedanceCapability("SEEDANCE_25_REFERENCE", "Seedance 2.5 全模态参考生视频",
                ModelCapability.Kind.VIDEO_REFERENCE, SEEDANCE_25_PREFIXES, true,
                SEEDANCE_RATIOS, roles, null, null,
                "官方 Seedance-2.5 全模态参考：reference_image ≤30、reference_video ≤10、reference_audio ≤10（flash 为 10/5/5）；"
                        + "支持纯音频输入；任务类型：全模态参考(new/edit/extend)、首尾帧、首帧、文生视频；"
                        + "edit 任务 duration 必须 -1 且输入视频 4~30s，extend 任务 ratio 必须 adaptive");
    }

    // ========== Seedance 2.0 ==========

    private ModelCapability seedance20T2V() {
        return seedanceCapability("SEEDANCE_20_T2V", "Seedance 2.0 文生视频",
                ModelCapability.Kind.VIDEO_T2V, SEEDANCE_20_PREFIXES, false,
                SEEDANCE_RATIOS, List.of(), List.of(List.of()), null,
                "官方 Seedance-2.0：参考图 0~9 + 参考视频 0~3 + 参考音频 0~3；不支持纯音频（须至少 1 个参考图或参考视频）；"
                        + "duration [4,15] 或 -1；ratio 可用 adaptive 或指定比例");
    }

    private ModelCapability seedance20FirstFrame() {
        return seedanceCapability("SEEDANCE_20_FIRST_FRAME", "Seedance 2.0 图生视频-首帧",
                ModelCapability.Kind.VIDEO_I2V, SEEDANCE_20_PREFIXES, false,
                SEEDANCE_RATIOS, List.of(seedanceImageRole("first_frame", "content[].image_url (role=first_frame)")),
                List.of(List.of("first_frame")), null,
                "官方 Seedance-2.0 首帧任务：ratio 可用 adaptive 或指定比例；首帧 image_url role=first_frame");
    }

    private ModelCapability seedance20FirstLastFrame() {
        return seedanceCapability("SEEDANCE_20_FIRST_LAST_FRAME", "Seedance 2.0 图生视频-首尾帧",
                ModelCapability.Kind.VIDEO_I2V, SEEDANCE_20_PREFIXES, false,
                SEEDANCE_RATIOS,
                List.of(seedanceImageRole("first_frame", "content[].image_url (role=first_frame)"),
                        seedanceImageRole("last_frame", "content[].image_url (role=last_frame)")),
                List.of(List.of("first_frame", "last_frame")), null,
                "官方 Seedance-2.0 首尾帧任务：需 2 个 image_url，role 必须显式 first_frame + last_frame；"
                        + "ratio 可用 adaptive 或指定比例；宽高比不同时以首帧为准、尾帧自动裁剪；允许首尾为同一张图");
    }

    private ModelCapability seedance20Reference() {
        List<ModelCapability.RefRoleSpec> roles = List.of(
                role("reference_image", "content[].image_url (role=reference_image)", 9, "参考图 0~9 张", true),
                role("reference_video", "content[].video_url (role=reference_video)", 3, "参考视频 0~3 个", true),
                role("reference_audio", "content[].audio_url (role=reference_audio)", 3, "参考音频 0~3 个", true));
        return seedanceCapability("SEEDANCE_20_REFERENCE", "Seedance 2.0 全模态参考生视频",
                ModelCapability.Kind.VIDEO_REFERENCE, SEEDANCE_20_PREFIXES, false,
                SEEDANCE_RATIOS, roles, null, List.of("reference_image", "reference_video"),
                "官方 Seedance-2.0 全模态参考：reference_image ≤9、reference_video ≤3、reference_audio ≤3；"
                        + "不允许纯音频输入，必须至少包含 1 个参考视频或参考图；ratio 可用 adaptive 或指定比例");
    }

    private ModelCapability seedanceCapability(String id, String displayName, ModelCapability.Kind kind,
                                               List<String> modelPrefixes, boolean v25,
                                               List<String> requestRatios, List<ModelCapability.RefRoleSpec> refRoles,
                                               List<List<String>> allowedRefCombos, List<String> requireAnyOfRoles,
                                               String docsNote) {
        double durationMax = v25 ? 30d : 15d;
        List<ParamSpec> requestSpecs = new ArrayList<>();
        requestSpecs.add(spec("ratio", "string", true, requestRatios, null, null, null, "adaptive", true,
                "输出比例；可选值随任务类型受限（" + docsNote + "）"));
        requestSpecs.add(spec("durationSeconds", "int", true, List.of("-1"), 4d, durationMax, null, "-1", true,
                "时长秒：官方范围 [4," + (v25 ? "30" : "15") + "]，-1 表示由模型决定（实际时长以查询结果为准）"));
        requestSpecs.add(spec("audioEnabled", "boolean", false, BOOLEAN_VALUES, null, null, null, "false", true,
                "是否生成音频（官方 parameters.generate_audio 默认 true；flymoo 缺省下发 false）"));
        if (!refRoles.isEmpty()) {
            requestSpecs.add(spec("refRoles", "array", false, null, null, null, null, null, true,
                    "参考素材角色，与 refMaterialIds 顺序一一对应；允许值见 refRoles"));
        }
        Map<String, ParamSpec> requestParams = params(requestSpecs.toArray(new ParamSpec[0]));
        Map<String, ParamSpec> providerParams = params(
                spec("model", "string", true, null, null, null, null, "ai_model.model", true, "Seedance 模型 ID（如 doubao-seedance-2-5-260628）"),
                spec("content", "array", true, null, null, null, null, null, true,
                        "content 数组：text 提示词 + image_url/video_url/audio_url；角色见 refRoles"),
                spec("parameters.resolution", "string", false,
                        v25 ? List.of("480p", "720p", "1080p", "4k") : List.of("480p", "720p", "1080p", "4k"),
                        null, null, null, "720p", false,
                        "分辨率（2.5-flash 仅 480p/720p；2.0-fast/mini 仅 480p/720p；未在 DTO 暴露）"),
                spec("parameters.ratio", "string", false, requestRatios, null, null, null, "adaptive", true,
                        "比例；2.5 首帧/首尾帧仅 adaptive；2.0 可 adaptive 或指定值"),
                spec("parameters.duration", "int", false, List.of("-1"), 4d, durationMax, null, "-1", true,
                        "时长秒 4~" + (v25 ? "30" : "15") + " 或 -1（官方默认 -1）"),
                spec("parameters.generate_audio", "boolean", false, BOOLEAN_VALUES, null, null, null, "true", true,
                        "音频开关（官方默认 true；2.0+ 立体声）"),
                spec("parameters.watermark", "boolean", false, BOOLEAN_VALUES, null, null, null, "false", false, "水印开关（未在 DTO 暴露）"),
                spec("parameters.output_format", "string", false, v25 ? List.of("mp4", "mov") : List.of("mp4"),
                        null, null, null, "mp4", false, v25 ? "输出格式 mp4/mov（2.5 系列支持 mov）" : "输出格式仅 mp4"),
                spec("parameters.omni_reference_task_type", "string", false,
                        v25 ? List.of("auto", "reference", "edit", "extend") : null, null, null, null,
                        v25 ? "auto" : null, false,
                        v25 ? "全模态参考任务类型 auto/reference/edit/extend（仅 2.5 系列；未在 DTO 暴露）" : null));
        List<String> mutex = new ArrayList<>();
        mutex.add("content[].image_url.role 仅允许 first_frame / last_frame / reference_image；"
                + "video_url.role 固定 reference_video；audio_url.role 固定 reference_audio");
        if (kind == ModelCapability.Kind.VIDEO_REFERENCE) {
            mutex.add(docsNote);
        } else {
            mutex.add(docsNote);
        }
        return new ModelCapability(
                id, displayName, DOU_BAO_PROVIDER, kind, modelPrefixes,
                requestParams, providerParams, refRoles, allowedRefCombos, requireAnyOfRoles,
                mutex, true, null, DOC_SEEDANCE_TASK, VERIFIED_DATE);
    }

    private static ModelCapability.RefRoleSpec seedanceImageRole(String role, String providerField) {
        return role(role, providerField, 1, "image_url 角色；最多 1 张", true);
    }

    // ========== 百炼通义万相视频 ==========

    private ModelCapability bailianWan27T2V() {
        Map<String, ParamSpec> requestParams = params(
                spec("ratio", "string", true, WAN27_RATIOS, null, null, null, "16:9", true,
                        "输出比例 16:9/9:16/1:1/4:3/3:4（官方默认 16:9）"),
                spec("durationSeconds", "int", true, null, 2d, 15d, null, "5", true, "时长秒 [2,15]，官方默认 5"),
                spec("audioEnabled", "boolean", false, List.of("false"), null, null, null, "false", false,
                        "wan2.7 无音频开关（无 audio_url 时自动生成音频）；仅接受 false 或缺省，true 拒绝"),
                spec("negativePrompt", "string", false, null, null, null, 500, null, true,
                        "反向提示词 ≤500 字符，对应官方 input.negative_prompt"),
                spec("seed", "int", false, null, 0d, 2147483647d, null, null, true,
                        "随机种子 [0,2147483647]，对应官方 parameters.seed"));
        Map<String, ParamSpec> providerParams = params(
                spec("model", "string", true, null, null, null, null, "wan2.7-t2v", true, "万相2.7文生视频模型 ID"),
                spec("input.prompt", "string", true, null, null, null, 5000, null, true, "正向提示词，≤5000 字符（超长自动截断）"),
                spec("input.negative_prompt", "string", false, null, null, null, 500, null, true, "反向提示词，≤500 字符"),
                spec("input.audio_url", "string", false, null, null, null, null, null, false, "音频 URL（wav/mp3，2~30s，≤15MB，超长截断；未在 DTO 暴露）"),
                spec("parameters.resolution", "string", false, List.of("720P", "1080P"), null, null, null, "1080P", false,
                        "分辨率 720P/1080P，默认 1080P（未在 DTO 暴露）"),
                spec("parameters.ratio", "string", false, WAN27_RATIOS, null, null, null, "16:9", true, "输出比例，默认 16:9"),
                spec("parameters.duration", "int", false, null, 2d, 15d, null, "5", true, "时长秒 [2,15]，默认 5"),
                spec("parameters.prompt_extend", "boolean", false, BOOLEAN_VALUES, null, null, null, "true", false, "提示词改写开关（未在 DTO 暴露）"),
                spec("parameters.watermark", "boolean", false, BOOLEAN_VALUES, null, null, null, "false", false, "水印开关（未在 DTO 暴露）"),
                spec("parameters.seed", "int", false, null, 0d, 2147483647d, null, null, true, "随机种子 [0,2147483647]"));
        return new ModelCapability(
                "BAILIAN_WAN27_T2V", "百炼万相2.7 文生视频（wan2.7-t2v）", TONG_YI_PROVIDER,
                ModelCapability.Kind.VIDEO_T2V, WAN27_T2V_PREFIXES,
                requestParams, providerParams,
                List.of(), List.of(List.of()), null,
                List.of("官方无参考图媒体输入（media 仅 i2v 支持）；无音频开关，audioEnabled 仅接受 false/缺省",
                        "模型文档：" + DOC_WAN_VIDEO_MODELS),
                true, 5000, DOC_WAN27_T2V, VERIFIED_DATE);
    }

    private ModelCapability bailianWan27I2V() {
        Map<String, ParamSpec> requestParams = params(
                spec("ratio", "string", false, WAN27_RATIOS, null, null, null, "16:9", false,
                        "官方 wan2.7-i2v 无 ratio 参数（输出比例跟随输入媒体，不保证精确、宽高为 16 的倍数）；兼容请求占位不下发"),
                spec("durationSeconds", "int", true, null, 2d, 15d, null, "5", true, "时长秒 [2,15]，官方默认 5"),
                spec("audioEnabled", "boolean", false, List.of("false"), null, null, null, "false", false,
                        "wan2.7 无音频开关；仅接受 false 或缺省，true 拒绝"),
                spec("negativePrompt", "string", false, null, null, null, 500, null, true,
                        "反向提示词 ≤500 字符，对应官方 input.negative_prompt"),
                spec("seed", "int", false, null, 0d, 2147483647d, null, null, true,
                        "随机种子 [0,2147483647]，对应官方 parameters.seed"),
                spec("refRoles", "array", false, null, null, null, null, null, true,
                        "参考素材角色，与 refMaterialIds 顺序一一对应；允许值 first_frame/last_frame/driving_audio/first_clip"));
        List<ModelCapability.RefRoleSpec> roles = List.of(
                role("first_frame", "input.media[type=first_frame].url", 1,
                        "图片：JPEG/JPG/PNG(无 alpha)/BMP/WEBP，宽高 [240,8000]，宽高比 1:8~8:1，≤20MB", true),
                role("last_frame", "input.media[type=last_frame].url", 1,
                        "图片约束同 first_frame；需与 first_frame 搭配", true),
                role("driving_audio", "input.media[type=driving_audio].url", 1,
                        "wav/mp3，2~30s，≤15MB，超长截断到视频时长；需与 first_frame 搭配", true),
                role("first_clip", "input.media[type=first_clip].url", 1,
                        "mp4/mov，2~10s，宽高 [240,4096]，宽高比 1:8~8:1，≤100MB；可与 last_frame 搭配", true));
        List<List<String>> combos = List.of(
                List.of("first_frame"),
                List.of("first_frame", "driving_audio"),
                List.of("first_frame", "last_frame"),
                List.of("first_frame", "last_frame", "driving_audio"),
                List.of("first_clip"),
                List.of("first_clip", "last_frame"));
        Map<String, ParamSpec> providerParams = params(
                spec("model", "string", true, null, null, null, null, "wan2.7-i2v-2026-04-25", true, "万相2.7图生视频模型 ID"),
                spec("input.prompt", "string", false, null, null, null, 5000, null, true, "正向提示词，≤5000 字符（官方可选）"),
                spec("input.negative_prompt", "string", false, null, null, null, 500, null, true, "反向提示词，≤500 字符"),
                spec("input.media", "array", true, null, null, null, null, null, true,
                        "媒体数组 [{type,url}]；type 仅 first_frame/last_frame/driving_audio/first_clip，每种最多 1 项；合法组合见 allowedRefCombos"),
                spec("parameters.resolution", "string", false, List.of("720P", "1080P"), null, null, null, "1080P", false,
                        "分辨率 720P/1080P，默认 1080P（未在 DTO 暴露）"),
                spec("parameters.duration", "int", false, null, 2d, 15d, null, "5", true, "时长秒 [2,15]，默认 5"),
                spec("parameters.prompt_extend", "boolean", false, BOOLEAN_VALUES, null, null, null, "true", false, "提示词改写开关（未在 DTO 暴露）"),
                spec("parameters.watermark", "boolean", false, BOOLEAN_VALUES, null, null, null, "false", false, "水印开关（未在 DTO 暴露）"),
                spec("parameters.seed", "int", false, null, 0d, 2147483647d, null, null, true, "随机种子 [0,2147483647]"));
        return new ModelCapability(
                "BAILIAN_WAN27_I2V", "百炼万相2.7 图生视频（wan2.7-i2v）", TONG_YI_PROVIDER,
                ModelCapability.Kind.VIDEO_I2V, WAN27_I2V_PREFIXES,
                requestParams, providerParams, roles, combos, null,
                List.of("input.media 每种 type 最多 1 项；仅允许六种合法组合：" + combos,
                        "官方无 ratio 参数（当前请求占位接受但不下发）；无音频开关，audioEnabled 仅接受 false/缺省",
                        "模型文档：" + DOC_WAN_VIDEO_MODELS),
                false, 5000, DOC_WAN27_I2V, VERIFIED_DATE);
    }

    // ========== helpers ==========

    private static ModelCapability.RefRoleSpec role(String role, String providerField, int maxCount,
                                                    String constraints, boolean forwarded) {
        return new ModelCapability.RefRoleSpec(role, providerField, maxCount, constraints, forwarded);
    }

    private static ModelCapability.ParamSpec spec(String name, String type, boolean required,
                                                  List<String> allowedValues, Double minValue, Double maxValue,
                                                  Integer maxLength, String defaultValue, boolean forwarded,
                                                  String description) {
        return specWhen(name, type, required, allowedValues, minValue, maxValue, maxLength, defaultValue,
                forwarded, null, null, null, null, description);
    }

    private static ModelCapability.ParamSpec specWhen(String name, String type, boolean required,
                                                      List<String> allowedValues, Double minValue, Double maxValue,
                                                      Integer maxLength, String defaultValue, boolean forwarded,
                                                      String requiredWhenParam, List<String> requiredWhenValues,
                                                      String activeWhenParam, List<String> activeWhenValues,
                                                      String description) {
        return new ModelCapability.ParamSpec(name, type, required, allowedValues, minValue, maxValue,
                maxLength, defaultValue, forwarded, requiredWhenParam, requiredWhenValues,
                activeWhenParam, activeWhenValues, description);
    }

    private static Map<String, ModelCapability.ParamSpec> params(ModelCapability.ParamSpec... specs) {
        Map<String, ModelCapability.ParamSpec> map = new LinkedHashMap<>();
        for (ModelCapability.ParamSpec spec : specs) {
            map.put(spec.name(), spec);
        }
        return Collections.unmodifiableMap(map);
    }

}
