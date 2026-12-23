package cn.iocoder.flymo.module.member.api.config;

import cn.iocoder.flymo.module.member.api.config.dto.MemberConfigRespDTO;
import cn.iocoder.flymo.module.member.convert.config.MemberConfigConvert;
import cn.iocoder.flymo.module.member.service.config.MemberConfigService;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import jakarta.annotation.Resource;

/**
 * 用户配置 API 实现类
 *
 * @author owen
 */
@Service
@Validated
public class MemberConfigApiImpl implements MemberConfigApi {

    @Resource
    private MemberConfigService memberConfigService;

    @Override
    public MemberConfigRespDTO getConfig() {
        return MemberConfigConvert.INSTANCE.convert01(memberConfigService.getConfig());
    }

}
