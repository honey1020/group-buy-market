package cn.bugstack.domain.activity.service.trial.factory;

import cn.bugstack.domain.activity.adapter.repository.IActivityRepository;
import cn.bugstack.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import cn.bugstack.domain.activity.model.valobj.SkuVO;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class QueryVOCompletableFutureFactory {
    /**
     * 创建团购活动折扣查询任务
     */
    public static CompletableFuture<GroupBuyActivityDiscountVO> createGroupBuyActivityQuery(
            String source,
            String channel,
            IActivityRepository activityRepository) {
        return CompletableFuture.supplyAsync(() ->
                activityRepository.queryGroupBuyActivityDiscountVO(source, channel)
        );
    }

    /**
     * 创建团购活动折扣查询任务（带线程池）
     */
    public static CompletableFuture<GroupBuyActivityDiscountVO> createGroupBuyActivityQuery(
            String source,
            String channel,
            IActivityRepository activityRepository,
            Executor executor) {
        return CompletableFuture.supplyAsync(() ->
                        activityRepository.queryGroupBuyActivityDiscountVO(source, channel),
                executor
        );
    }

    /**
     * 创建团购商品查询任务
     */
    public static CompletableFuture<SkuVO> createSkuQuery(
            String goodsId,
            IActivityRepository activityRepository) {
        return CompletableFuture.supplyAsync(() ->
                        activityRepository.querySkuByGoodsId(goodsId)
        );
    }

    /**
     * 创建团购商品查询任务（带线程池）
     */
    public static CompletableFuture<SkuVO> createSkuQuery(
            String goodsId,
            IActivityRepository activityRepository,
            Executor executor) {
        return CompletableFuture.supplyAsync(() ->
                        activityRepository.querySkuByGoodsId(goodsId),
                executor
        );
    }
}
