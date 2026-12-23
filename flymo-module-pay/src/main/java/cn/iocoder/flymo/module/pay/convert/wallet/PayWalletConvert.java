package cn.iocoder.flymo.module.pay.convert.wallet;

import cn.iocoder.flymo.framework.common.pojo.PageResult;
import cn.iocoder.flymo.module.pay.controller.admin.wallet.vo.wallet.PayWalletRespVO;
import cn.iocoder.flymo.module.pay.controller.app.wallet.vo.wallet.AppPayWalletRespVO;
import cn.iocoder.flymo.module.pay.dal.dataobject.wallet.PayWalletDO;
import org.mapstruct.Mapper;
import org.mapstruct.factory.Mappers;

@Mapper
public interface PayWalletConvert {

    PayWalletConvert INSTANCE = Mappers.getMapper(PayWalletConvert.class);

    AppPayWalletRespVO convert(PayWalletDO bean);

    PayWalletRespVO convert02(PayWalletDO bean);

    PageResult<PayWalletRespVO> convertPage(PageResult<PayWalletDO> page);

}
