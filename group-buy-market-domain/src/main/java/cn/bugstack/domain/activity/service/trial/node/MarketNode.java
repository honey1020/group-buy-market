package cn.bugstack.domain.activity.service.trial.node;

import cn.bugstack.domain.activity.model.entity.MarketProductEntity;
import cn.bugstack.domain.activity.model.entity.TrialBalanceEntity;
import cn.bugstack.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import cn.bugstack.domain.activity.model.valobj.SkuVO;
import cn.bugstack.domain.activity.service.trial.AbstractGroupBuyMarketSupport;
import cn.bugstack.domain.activity.service.trial.factory.DefaultActivityStrategyFactory;
import cn.bugstack.domain.activity.service.trial.factory.QueryVOCompletableFutureFactory;
import cn.bugstack.domain.activity.service.trial.thread.QueryGroupBuyActivityDiscountVOThreadTask;
import cn.bugstack.domain.activity.service.trial.thread.QuerySkuVOFromDBThreadTask;
import cn.bugstack.types.design.framework.tree.StrategyHandler;
import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.LazyInitializationExcludeFilter;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.concurrent.*;

/**
 * @author Fuzhengwei bugstack.cn @小傅哥
 * @description 营销优惠节点
 * @create 2024-12-14 14:30
 */
@Slf4j
@Service
public class MarketNode extends AbstractGroupBuyMarketSupport<MarketProductEntity, DefaultActivityStrategyFactory.DynamicContext, TrialBalanceEntity> {

    @Resource
    private ThreadPoolExecutor threadPoolExecutor;
    @Resource
    private EndNode endNode;
    @Autowired
    private LazyInitializationExcludeFilter scheduledBeanLazyInitializationExcludeFilter;

    @Override
    protected void multiThread(MarketProductEntity requestParameter, DefaultActivityStrategyFactory.DynamicContext dynamicContext) throws ExecutionException, InterruptedException, TimeoutException {
        //doFutureTask(requestParameter,dynamicContext);
        doCompletableFuture(requestParameter,dynamicContext);
        System.out.println(JSON.toJSON(dynamicContext.getSkuVO()));
        System.out.println(JSON.toJSON(dynamicContext.getGroupBuyActivityDiscountVO()));

        log.info("拼团商品查询试算服务-MarketNode userId:{} 异步线程加载数据「GroupBuyActivityDiscountVO、SkuVO」完成", requestParameter.getUserId());
    }

    @Override
    public TrialBalanceEntity doApply(MarketProductEntity requestParameter, DefaultActivityStrategyFactory.DynamicContext dynamicContext) throws Exception {
        log.info("拼团商品查询试算服务-MarketNode userId:{} requestParameter:{}", requestParameter.getUserId(), JSON.toJSONString(requestParameter));

        // todo xfg 拼团优惠试算

        return router(requestParameter, dynamicContext);
    }

    @Override
    public StrategyHandler<MarketProductEntity, DefaultActivityStrategyFactory.DynamicContext, TrialBalanceEntity> get(MarketProductEntity requestParameter, DefaultActivityStrategyFactory.DynamicContext dynamicContext) throws Exception {
        return endNode;
    }

    private void doFutureTask(MarketProductEntity requestParameter, DefaultActivityStrategyFactory.DynamicContext dynamicContext) throws ExecutionException, InterruptedException, TimeoutException {
        // 异步查询活动配置
        QueryGroupBuyActivityDiscountVOThreadTask queryGroupBuyActivityDiscountVOThreadTask = new QueryGroupBuyActivityDiscountVOThreadTask(requestParameter.getSource(), requestParameter.getChannel(), repository);
        FutureTask<GroupBuyActivityDiscountVO> groupBuyActivityDiscountVOFutureTask = new FutureTask<>(queryGroupBuyActivityDiscountVOThreadTask);
        threadPoolExecutor.execute(groupBuyActivityDiscountVOFutureTask);

        // 异步查询商品信息 - 在实际生产中，商品有同步库或者调用接口查询。这里暂时使用DB方式查询。
        QuerySkuVOFromDBThreadTask querySkuVOFromDBThreadTask = new QuerySkuVOFromDBThreadTask(requestParameter.getGoodsId(), repository);
        FutureTask<SkuVO> skuVOFutureTask = new FutureTask<>(querySkuVOFromDBThreadTask);
        threadPoolExecutor.execute(skuVOFutureTask);

        // 写入上下文 - 对于一些复杂场景，获取数据的操作，有时候会在下N个节点获取，这样前置查询数据，可以提高接口响应效率


        dynamicContext.setGroupBuyActivityDiscountVO(groupBuyActivityDiscountVOFutureTask.get(timeout, TimeUnit.MINUTES));
        dynamicContext.setSkuVO(skuVOFutureTask.get(timeout, TimeUnit.MINUTES));
    }

    private void doCompletableFuture(MarketProductEntity requestParameter, DefaultActivityStrategyFactory.DynamicContext dynamicContext) throws ExecutionException, InterruptedException {

        CompletableFuture<GroupBuyActivityDiscountVO> GroupBuyActivityDiscountVOFuture =
                CompletableFuture.supplyAsync(() ->
                                        repository.queryGroupBuyActivityDiscountVOWithRedisCache(
                                                requestParameter.getSource(),
                                                requestParameter.getChannel()
                                        ),
                                threadPoolExecutor
                        ).orTimeout(timeout, TimeUnit.MINUTES)
                        .exceptionally(ex -> {
                            log.error("查询拼团活动优惠配置超时或失败，userId: {}, source: {}, channel: {}",
                                    requestParameter.getUserId(), requestParameter.getSource(), requestParameter.getChannel(), ex);
                            // 返回默认值，避免整个流程失败
                            return new GroupBuyActivityDiscountVO();
                        });

        CompletableFuture<SkuVO> SkuVOFuture =
                CompletableFuture.supplyAsync(() ->
                                        repository.querySkuByGoodsIdWithRedisCache(
                                                requestParameter.getGoodsId()
                                        ),
                                threadPoolExecutor
                        ).orTimeout(timeout, TimeUnit.MINUTES)
                        .exceptionally(ex -> {
                            log.error("查询商品信息超时或失败，userId: {}, goodsId: {}",
                                    requestParameter.getUserId(), requestParameter.getGoodsId(), ex);
                            // 返回默认值，避免整个流程失败
                            return new SkuVO();
                        });

        CompletableFuture.allOf(GroupBuyActivityDiscountVOFuture, SkuVOFuture)
                .orTimeout(timeout, TimeUnit.MINUTES)
                .exceptionally(ex -> {
                    log.error("异步查询超时或失败", ex);
                    return null;
                })
                .get(); // 阻塞等待所有完成
        // 3. 获取并设置结果
        dynamicContext.setGroupBuyActivityDiscountVO(GroupBuyActivityDiscountVOFuture.join());
        dynamicContext.setSkuVO(SkuVOFuture.join());
    }

}
