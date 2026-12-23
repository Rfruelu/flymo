package cn.iocoder.flymo.module.flymoo.service.prompt;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.framework.common.util.object.BeanUtils;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptPageReqDTO;
import cn.iocoder.flymo.module.flymoo.controller.admin.prompt.vo.PromptSaveReqDTO;
import cn.iocoder.flymo.module.flymoo.dal.dataobject.prompt.PromptDO;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptCategoryMapper;
import cn.iocoder.flymo.module.flymoo.dal.mysql.prompt.PromptMapper;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.flymo.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_CATEGORY_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_NOT_EXISTS;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_TEMPLATE_CODE_IMMUTABLE;
import static cn.iocoder.flymo.module.flymoo.enums.ErrorCodeConstants.PROMPT_TEMPLATE_CODE_INVALID;

/**
 * 提示词模板 Service 实现类：每行 = 不可变版本，编辑生成新版本
 */
@Service
@Validated
public class PromptServiceImpl implements PromptService {

    /**
     * 状态：启用（缺省值）
     */
    private static final int STATUS_ENABLE = 0;

    private static final String TEMPLATE_LOCK_PREFIX = "flymoo:prompt:template:";

    @Resource
    private PromptMapper promptMapper;

    @Resource
    private PromptCategoryMapper promptCategoryMapper;

    @Resource
    private RedissonClient redissonClient;

    @Override
    public Long savePrompt(PromptSaveReqDTO req) {
        // 1. 校验类别存在与变量定义合法
        validateCategoryExists(req.getCategoryId());
        PromptTemplateRenderer.validateVariables(req.getVariables());
        if (req.getId() == null) {
            return createPrompt(req);
        }
        return createNewVersion(req);
    }

    private Long createPrompt(PromptSaveReqDTO req) {
        String templateCode = StrUtil.trimToEmpty(req.getTemplateCode());
        validateTemplateCode(templateCode);
        PromptDO prompt = BeanUtils.toBean(req, PromptDO.class);
        prompt.setId(null);
        prompt.setTemplateCode(templateCode);
        if (prompt.getStatus() == null) {
            prompt.setStatus(STATUS_ENABLE);
        }
        RLock lock = lockTemplate(templateCode);
        try {
            prompt.setVersion(promptMapper.selectMaxVersion(templateCode) + 1);
            promptMapper.insert(prompt);
        } finally {
            unlock(lock);
        }
        return prompt.getId();
    }

    private Long createNewVersion(PromptSaveReqDTO req) {
        PromptDO existing = validatePromptExists(req.getId());
        String templateCode = resolveTemplateCode(existing);
        if (StrUtil.isNotBlank(req.getTemplateCode())
                && !templateCode.equals(StrUtil.trimToEmpty(req.getTemplateCode()))) {
            throw exception(PROMPT_TEMPLATE_CODE_IMMUTABLE);
        }
        RLock lock = lockTemplate(templateCode);
        try {
            PromptDO newVersion = BeanUtils.toBean(req, PromptDO.class);
            newVersion.setId(null);
            newVersion.setTemplateCode(templateCode);
            newVersion.setVersion(promptMapper.selectMaxVersion(templateCode) + 1);
            if (newVersion.getStatus() == null) {
                newVersion.setStatus(STATUS_ENABLE);
            }
            promptMapper.insert(newVersion);
            return newVersion.getId();
        } finally {
            unlock(lock);
        }
    }

    private void validateTemplateCode(String templateCode) {
        if (StrUtil.isBlank(templateCode)
                || !PromptTemplateRenderer.TEMPLATE_CODE.matcher(templateCode).matches()) {
            throw exception(PROMPT_TEMPLATE_CODE_INVALID);
        }
    }

    private String resolveTemplateCode(PromptDO existing) {
        return StrUtil.blankToDefault(existing.getTemplateCode(), "TPL" + existing.getId());
    }

    private RLock lockTemplate(String templateCode) {
        if (redissonClient == null) {
            return null;
        }
        RLock lock = redissonClient.getLock(TEMPLATE_LOCK_PREFIX + templateCode);
        if (lock != null) {
            lock.lock();
        }
        return lock;
    }

    private void unlock(RLock lock) {
        if (lock != null && lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

    @Override
    public void updatePromptStatus(Long id, Integer status) {
        // 1. 校验存在
        validatePromptExists(id);
        // 2. 启停（重复调用结果一致，幂等）
        PromptDO update = new PromptDO();
        update.setId(id);
        update.setStatus(status);
        promptMapper.updateById(update);
    }

    @Override
    public void deletePrompt(Long id) {
        validatePromptExists(id);
        // 逻辑删除
        promptMapper.deleteById(id);
    }

    @Override
    public PromptDO getPrompt(Long id) {
        return validatePromptExists(id);
    }

    @Override
    public PageResult<PromptDO> getPromptPage(PromptPageReqDTO req) {
        return promptMapper.selectPage(req);
    }

    @Override
    public List<PromptDO> getPromptVersions(String templateCode) {
        if (StrUtil.isBlank(templateCode)) {
            return List.of();
        }
        return promptMapper.selectVersionsByTemplateCode(templateCode.trim());
    }

    private void validateCategoryExists(Long id) {
        if (promptCategoryMapper.selectById(id) == null) {
            throw exception(PROMPT_CATEGORY_NOT_EXISTS);
        }
    }

    private PromptDO validatePromptExists(Long id) {
        PromptDO prompt = promptMapper.selectById(id);
        if (prompt == null) {
            throw exception(PROMPT_NOT_EXISTS);
        }
        return prompt;
    }

}
