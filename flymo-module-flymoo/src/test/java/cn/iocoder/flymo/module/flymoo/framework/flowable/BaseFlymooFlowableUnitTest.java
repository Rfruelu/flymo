package cn.iocoder.flymo.module.flymoo.framework.flowable;

import cn.iocoder.flymo.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.flymo.module.bpm.dal.dataobject.definition.BpmProcessDefinitionInfoDO;
import cn.iocoder.flymo.module.bpm.dal.redis.BpmProcessIdRedisDAO;
import cn.iocoder.flymo.module.bpm.enums.definition.BpmModelTypeEnum;
import cn.iocoder.flymo.module.bpm.framework.flowable.config.BpmFlowableConfiguration;
import cn.iocoder.flymo.module.bpm.framework.flowable.core.candidate.BpmTaskCandidateInvoker;
import cn.iocoder.flymo.module.bpm.framework.flowable.core.listener.BpmProcessInstanceEventListener;
import cn.iocoder.flymo.module.bpm.framework.flowable.core.listener.BpmTaskEventListener;
import cn.iocoder.flymo.module.bpm.service.comment.BpmCommentService;
import cn.iocoder.flymo.module.bpm.service.definition.BpmFormService;
import cn.iocoder.flymo.module.bpm.service.definition.BpmModelService;
import cn.iocoder.flymo.module.bpm.service.definition.BpmProcessDefinitionService;
import cn.iocoder.flymo.module.bpm.service.message.BpmMessageService;
import cn.iocoder.flymo.module.bpm.service.task.BpmProcessInstanceCopyService;
import cn.iocoder.flymo.module.bpm.service.task.BpmProcessInstanceServiceImpl;
import cn.iocoder.flymo.module.bpm.service.task.BpmTaskServiceImpl;
import cn.iocoder.flymo.module.ai.service.model.AiModelService;
import cn.iocoder.flymo.module.flymoo.framework.config.FlymooProperties;
import cn.iocoder.flymo.module.flymoo.listener.LaunchNodePlanListener;
import cn.iocoder.flymo.module.flymoo.listener.LaunchPlatformReviewListener;
import cn.iocoder.flymo.module.flymoo.listener.LaunchProcessStatusListener;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationCallService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationResultService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiGenerationServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiImageGenerationExecutor;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiImageSizeCalculator;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.AiVideoGenerationExecutor;
import cn.iocoder.flymo.module.flymoo.service.ledger.LaunchLedgerServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.material.MaterialService;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityMatrix;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.capability.ModelCapabilityValidator;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationAdapterRouter;
import cn.iocoder.flymo.module.flymoo.service.aigeneration.adapter.VideoGenerationContextBuilder;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchMessageServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.process.LaunchProcessServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.prompt.PromptServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.style.LaunchStyleServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchNodePlanServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchPlatformReviewServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchRequirementServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskRecordServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskServiceImpl;
import cn.iocoder.flymo.module.flymoo.service.task.LaunchTaskTxService;
import cn.iocoder.flymo.module.flymoo.service.task.handler.AiGenerationNodeHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.DefaultNodeHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.NodeHandlerFactory;
import cn.iocoder.flymo.module.flymoo.service.task.handler.PageReviewHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.ProductLaunchHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.StylingPlanOutputHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.StylingPlanReviewHandler;
import cn.iocoder.flymo.module.flymoo.service.task.handler.VideoReviewHandler;
import cn.iocoder.flymo.module.system.api.dept.DeptApi;
import cn.iocoder.flymo.module.system.api.user.AdminUserApi;
import cn.iocoder.flymo.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.flowable.engine.RepositoryService;
import org.flowable.spring.boot.ProcessEngineAutoConfiguration;
import org.flowable.spring.boot.ProcessEngineServicesAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 依赖真实 Flowable 引擎的飞飞牛集成测试基类（H2）。
 *
 * <p>参照 bpm 模块 BaseFlowableUnitTest：加载真实 BpmProcessInstanceServiceImpl / BpmTaskServiceImpl
 * 与 Flowable 事件监听器，以及 flymoo 全部 Service / NodeHandler / 状态监听器，
 * 保证「创建实例 → 任务创建 → 完成推进 → 流程结束事件 → 业务状态回写」全链路与生产一致。
 * 其它模块 DB 相关 Service 统一 Mock。</p>
 *
 * <p>RedissonClient 用真实 ReentrantLock 模拟分布式锁语义（tryLock 非阻塞、持有者可解锁），
 * 不依赖真实 Redis；并发办理用例可据此确定性复现 TASK_PROCESSING。</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        classes = BaseFlymooFlowableUnitTest.Application.class)
@ActiveProfiles("unit-test")
@TestPropertySource(properties = {
        // Flowable 8 的 H2 脚本使用旧式 identity 语法，LEGACY 模式兼容该语法；业务表由测试显式导入
        "spring.datasource.url=jdbc:h2:mem:flymoo-flowable-testdb;MODE=LEGACY;DATABASE_TO_UPPER=false;NON_KEYWORDS=value",
        "spring.sql.init.mode=never",
        // 关闭异步执行器，避免后台线程与测试交错执行
        "flowable.async-executor-activate=false"
})
public abstract class BaseFlymooFlowableUnitTest {

    /**
     * 锁 key → 真实 ReentrantLock，测试可据此模拟「持锁慢办理」
     */
    protected static final Map<String, ReentrantLock> REAL_LOCKS = new ConcurrentHashMap<>();

    private static final Map<String, RLock> RLOCKS = new ConcurrentHashMap<>();

    @MockitoBean
    protected BpmProcessDefinitionService processDefinitionService;
    @MockitoBean
    protected BpmModelService modelService;
    @MockitoBean
    protected BpmCommentService commentService;
    @MockitoBean
    protected BpmMessageService messageService;
    @MockitoBean
    protected BpmFormService formService;
    @MockitoBean
    protected BpmProcessInstanceCopyService processInstanceCopyService;
    @MockitoBean
    protected BpmProcessIdRedisDAO processIdRedisDAO;
    @MockitoBean
    protected AdminUserApi adminUserApi;
    @MockitoBean
    protected DeptApi deptApi;
    @MockitoBean
    protected AiModelService aiModelService;
    @MockitoBean
    protected AiImageGenerationExecutor imageExecutor;
    @MockitoBean
    protected AiVideoGenerationExecutor videoExecutor;
    @MockitoBean
    protected VideoGenerationAdapterRouter adapterRouter;
    @MockitoBean
    protected VideoGenerationContextBuilder contextBuilder;
    @MockitoBean
    protected AiGenerationResultService resultService;
    @MockitoBean
    protected AiGenerationCallService callService;
    @MockitoBean
    protected MaterialService materialService;

    @Import({BaseDbUnitTest.Application.class, BpmFlowableConfiguration.class,
            BpmTaskServiceImpl.class, BpmProcessInstanceServiceImpl.class,
            BpmTaskEventListener.class, BpmProcessInstanceEventListener.class,
            LaunchProcessServiceImpl.class, LaunchMessageServiceImpl.class, LaunchTaskServiceImpl.class, LaunchLedgerServiceImpl.class,
            LaunchRequirementServiceImpl.class,
            LaunchTaskTxService.class, LaunchTaskRecordServiceImpl.class, LaunchStyleServiceImpl.class,
            LaunchNodePlanServiceImpl.class, NodeHandlerFactory.class, DefaultNodeHandler.class,
            AiGenerationNodeHandler.class,
            LaunchProcessStatusListener.class, LaunchNodePlanListener.class, StylingPlanReviewHandler.class,
            PageReviewHandler.class, VideoReviewHandler.class, LaunchPlatformReviewServiceImpl.class,
            LaunchPlatformReviewListener.class, ProductLaunchHandler.class, StylingPlanOutputHandler.class,
            AiGenerationServiceImpl.class, AiImageSizeCalculator.class, PromptServiceImpl.class,
            ModelCapabilityMatrix.class, ModelCapabilityValidator.class,
            FlymooProperties.class})
    @ImportAutoConfiguration({ProcessEngineAutoConfiguration.class, ProcessEngineServicesAutoConfiguration.class,
            TransactionAutoConfiguration.class})
    public static class Application {

        @Bean("testBpmTaskCandidateInvoker")
        @Primary
        public BpmTaskCandidateInvoker bpmTaskCandidateInvoker() {
            BpmTaskCandidateInvoker invoker = mock(BpmTaskCandidateInvoker.class);
            when(invoker.calculateUsersByTask(any())).thenReturn(Set.of(1L));
            return invoker;
        }

        @Bean
        public RedissonClient redissonClient() {
            RedissonClient client = mock(RedissonClient.class);
            when(client.getLock(anyString())).thenAnswer(invocation -> {
                String key = invocation.getArgument(0);
                return RLOCKS.computeIfAbsent(key, k -> {
                    ReentrantLock real = REAL_LOCKS.computeIfAbsent(k, x -> new ReentrantLock());
                    RLock rLock = mock(RLock.class);
                    when(rLock.tryLock()).thenAnswer(i -> real.tryLock());
                    when(rLock.isHeldByCurrentThread()).thenAnswer(i -> real.isHeldByCurrentThread());
                    doAnswer(i -> {
                        real.unlock();
                        return null;
                    }).when(rLock).unlock();
                    return rLock;
                });
            });
            return client;
        }

    }

    @Resource(name = "testBpmTaskCandidateInvoker")
    protected BpmTaskCandidateInvoker taskCandidateInvoker;

    @Resource
    protected RedissonClient redissonClient;

    @BeforeEach
    public void resetMocks() {
        reset(taskCandidateInvoker);
        when(taskCandidateInvoker.calculateUsersByTask(any())).thenReturn(Set.of(1L));
        REAL_LOCKS.clear();
        RLOCKS.clear();
    }

    /**
     * 将流程定义、模型、用户相关的 Mock 委托给真实 Flowable 引擎，模拟业务表中已有对应数据
     */
    @SuppressWarnings("unchecked")
    protected void mockFlowableBackedServices(RepositoryService repositoryService) {
        when(processDefinitionService.getActiveProcessDefinition(anyString())).thenAnswer(invocation ->
                repositoryService.createProcessDefinitionQuery().processDefinitionKey(invocation.getArgument(0))
                        .latestVersion().singleResult());
        when(processDefinitionService.getProcessDefinition(anyString())).thenAnswer(invocation ->
                repositoryService.createProcessDefinitionQuery().processDefinitionId(invocation.getArgument(0))
                        .singleResult());
        when(processDefinitionService.getProcessDefinitionBpmnModel(anyString())).thenAnswer(invocation ->
                repositoryService.getBpmnModel(invocation.getArgument(0)));
        when(processDefinitionService.getProcessDefinitionInfo(anyString())).thenAnswer(invocation ->
                new BpmProcessDefinitionInfoDO().setProcessDefinitionId(invocation.getArgument(0))
                        .setModelType(BpmModelTypeEnum.BPMN.getType()).setAllowWithdrawTask(true));
        when(processDefinitionService.canUserStartProcessDefinition(any(), any())).thenReturn(true);
        when(modelService.getBpmnModelByDefinitionId(anyString())).thenAnswer(invocation ->
                repositoryService.getBpmnModel(invocation.getArgument(0)));
        when(adminUserApi.getUser(any())).thenAnswer(invocation -> buildUser(invocation.getArgument(0)));
        when(adminUserApi.getUserList(anyCollection())).thenAnswer(invocation ->
                ((Collection<Long>) invocation.getArgument(0)).stream().map(BaseFlymooFlowableUnitTest::buildUser).toList());
        when(adminUserApi.getUserMap(anyCollection())).thenAnswer(invocation ->
                ((Collection<Long>) invocation.getArgument(0)).stream()
                        .collect(Collectors.toMap(Function.identity(), BaseFlymooFlowableUnitTest::buildUser)));
    }

    private static AdminUserRespDTO buildUser(Long id) {
        return new AdminUserRespDTO().setId(id).setNickname("用户" + id);
    }

}