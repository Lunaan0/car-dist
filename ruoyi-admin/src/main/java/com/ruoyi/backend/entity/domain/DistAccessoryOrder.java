package com.ruoyi.backend.entity.domain;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import java.time.LocalDateTime;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("dist_accessory_order")
public class DistAccessoryOrder extends BaseEntity {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String orderNo;

    private Long userId;

    /** 下单门店。业务员端按此字段隔离查看本店配件订单。 */
    private Long storeId;

    /**
     * 订单归属业务员，关联 dist_user.id。
     *
     * <p>在下单时根据客户的推荐业务员锁定，后续业务员端仅能读取和推进
     * 自己归属的订单，不因客户或业务员的门店关系变更而改变历史归属。</p>
     */
    private Long salesmanId;

    /** 承接配送或到店安装的服务技师；配件订单没有技能门槛，但同一订单只能被一名技师承接。 */
    private Long technicianId;

    private Integer orderStatus;

    private Integer payType;

    private BigDecimal totalAmount;

    private BigDecimal discountAmount;

    private BigDecimal payAmount;

    private String receiverName;

    private String receiverPhone;

    private String receiverAddress;

    /** 安装方式快照：STORE_INSTALL 到店安装，HOME_INSTALL 上门安装。 */
    private String installationMethod;

    /** 待付款截止时间，创建后 15 分钟内未支付即自动取消。 */
    private LocalDateTime paymentExpireTime;

    /** 取消时间；支付超时与用户主动取消均记录。 */
    private LocalDateTime canceledAt;

    /** 取消原因快照；用户取消必填，超时取消由系统写入固定原因。 */
    private String cancelReason;

    /** 实际付款时间，不保存预计送货时间。 */
    private LocalDateTime paidAt;

    /** 实际发货时间。 */
    private LocalDateTime shippedAt;

    /** 实际安装完成时间；不需要安装的订单保持为空。 */
    private LocalDateTime installedAt;

    /** 订单实际完成时间。 */
    private LocalDateTime completedAt;

    /** 技师完成配送或安装时提交的现场图片对象键 JSON 数组；未上传时为空。 */
    private String completionImages;

    /** 技师完成配送或安装时填写的补充说明；未填写时为空。 */
    private String completionRemark;

    /** 配送方式，如"快递配送"、"门店自提"。 */
    private String deliveryMethod;

    /**
     * 逻辑删除标记：0 表示正常，2 表示已删除。订单记录保留用于对账，不执行物理删除。
     */
    @TableLogic(value = "0", delval = "2")
    private String delFlag;

    /** 后台订单中心隐藏标志：0显示，1隐藏；不影响用户端订单和分佣。 */
    private String adminDeleted;
}
