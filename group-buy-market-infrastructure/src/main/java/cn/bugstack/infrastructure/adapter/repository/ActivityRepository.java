package cn.bugstack.infrastructure.adapter.repository;

import cn.bugstack.domain.activity.adapter.repository.IActivityRepository;
import cn.bugstack.domain.activity.model.valobj.GroupBuyActivityDiscountVO;
import cn.bugstack.domain.activity.model.valobj.SkuVO;
import cn.bugstack.infrastructure.dao.IGroupBuyActivityDao;
import cn.bugstack.infrastructure.dao.IGroupBuyDiscountDao;
import cn.bugstack.infrastructure.dao.ISkuDao;
import cn.bugstack.infrastructure.dao.po.GroupBuyActivity;
import cn.bugstack.infrastructure.dao.po.GroupBuyDiscount;
import cn.bugstack.infrastructure.dao.po.Sku;
import com.alibaba.fastjson.JSONObject;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.alibaba.fastjson.JSON;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.util.concurrent.TimeUnit;

/**
 * @author Fuzhengwei bugstack.cn @小傅哥
 * @description 活动仓储
 * @create 2024-12-21 10:10
 */
@Repository
@Slf4j
public class ActivityRepository implements IActivityRepository {

    @Resource
    private IGroupBuyActivityDao groupBuyActivityDao;
    @Resource
    private IGroupBuyDiscountDao groupBuyDiscountDao;
    @Resource
    private RedisTemplate<String, String> redisTemplate;
    @Resource
    private ISkuDao skuDao;

    @Resource(name = "localCache")
    private Cache<String, String> localCache;

    @Override
    public GroupBuyActivityDiscountVO queryGroupBuyActivityDiscountVO(String source, String channel) {
        // 先从redis中查询


        // 根据SC渠道值查询配置中最新的1个有效的活动
        GroupBuyActivity groupBuyActivityReq = new GroupBuyActivity();
        groupBuyActivityReq.setSource(source);
        groupBuyActivityReq.setChannel(channel);
        GroupBuyActivity groupBuyActivityRes = groupBuyActivityDao.queryValidGroupBuyActivity(groupBuyActivityReq);

        String discountId = groupBuyActivityRes.getDiscountId();

        GroupBuyDiscount groupBuyDiscountRes = groupBuyDiscountDao.queryGroupBuyActivityDiscountByDiscountId(discountId);
        GroupBuyActivityDiscountVO.GroupBuyDiscount groupBuyDiscount = GroupBuyActivityDiscountVO.GroupBuyDiscount.builder()
                .discountName(groupBuyDiscountRes.getDiscountName())
                .discountDesc(groupBuyDiscountRes.getDiscountDesc())
                .discountType(groupBuyDiscountRes.getDiscountType())
                .marketPlan(groupBuyDiscountRes.getMarketPlan())
                .marketExpr(groupBuyDiscountRes.getMarketExpr())
                .tagId(groupBuyDiscountRes.getTagId())
                .build();

        return GroupBuyActivityDiscountVO.builder()
                .activityId(groupBuyActivityRes.getActivityId())
                .activityName(groupBuyActivityRes.getActivityName())
                .source(groupBuyActivityRes.getSource())
                .channel(groupBuyActivityRes.getChannel())
                .goodsId(groupBuyActivityRes.getGoodsId())
                .groupBuyDiscount(groupBuyDiscount)
                .groupType(groupBuyActivityRes.getGroupType())
                .takeLimitCount(groupBuyActivityRes.getTakeLimitCount())
                .target(groupBuyActivityRes.getTarget())
                .validTime(groupBuyActivityRes.getValidTime())
                .status(groupBuyActivityRes.getStatus())
                .startTime(groupBuyActivityRes.getStartTime())
                .endTime(groupBuyActivityRes.getEndTime())
                .tagId(groupBuyActivityRes.getTagId())
                .tagScope(groupBuyActivityRes.getTagScope())
                .build();
    }

    @Override
    public GroupBuyActivityDiscountVO queryGroupBuyActivityDiscountVOWithRedisCache(String source, String channel) {
        // 1. 构建缓存key
        String cacheKey = String.format("activity:discount:%s:%s", source, channel);

        try {
            // 2. 先查询Guava本地缓存(一级缓存)
            String localCachedData = localCache.getIfPresent(cacheKey);
            if (!StringUtils.isBlank(localCachedData) ) {
                log.info("从Guava本地缓存获取活动优惠配置，source: {}, channel: {}", source, channel);
                return JSON.parseObject(localCachedData, GroupBuyActivityDiscountVO.class);
            }
            log.info("本地缓存未命中, source: {}, channel: {}", source, channel);

            // 3. 查询redis缓存(二级缓存)
            String cachedData = redisTemplate.opsForValue().get(cacheKey);
            if (!StringUtils.isBlank(cachedData)) {
                log.info("从Redis缓存获取活动优惠配置，source: {}, channel: {}", source, channel);
                GroupBuyActivityDiscountVO groupBuyActivityDiscountVO = JSON.parseObject(cachedData, GroupBuyActivityDiscountVO.class);
                localCache.put(cacheKey,cachedData);
                localCache.put("1","哈哈哈");
                return groupBuyActivityDiscountVO;
            }

            log.info("Redis缓存未命中，查询数据库，source: {}, channel: {}", source, channel);
            GroupBuyActivityDiscountVO discountVO = queryGroupBuyActivityDiscountVO(source, channel);

            // 4. 将查询结果写入本地缓存和Redis缓存, 并设置redis设置过期时间为5分钟
            if (discountVO != null) {
                String jsonData = JSON.toJSONString(discountVO);
                localCache.put(cacheKey,jsonData);
                redisTemplate.opsForValue().set(cacheKey, jsonData, 5, TimeUnit.MINUTES);
                log.info("将活动优惠配置写入缓存，source: {}, channel: {}", source, channel);
            }

            return discountVO;
        } catch (Exception e) {
            log.error("查询活动优惠配置缓存失败，source: {}, channel: {}, 降级为直接查询数据库", source, channel, e);
            // 缓存异常时降级为直接查询数据库
            return queryGroupBuyActivityDiscountVO(source, channel);
        }
    }

    @Override
    public SkuVO querySkuByGoodsId(String goodsId) {
        Sku sku = skuDao.querySkuByGoodsId(goodsId);
        return SkuVO.builder()
                .goodsId(sku.getGoodsId())
                .goodsName(sku.getGoodsName())
                .originalPrice(sku.getOriginalPrice())
                .build();
    }

    @Override
    public SkuVO querySkuByGoodsIdWithRedisCache(String goodsId) {
        // 1. 构建缓存key
        String cacheKey = String.format("activity:sku:%s", goodsId);

        try {
            // 2. 查询本地缓存
            String localCachedData = localCache.getIfPresent(cacheKey);
            if (!StringUtils.isBlank(localCachedData)) {
                log.info("从Guava本地缓存获取商品信息，goodsId: {}", goodsId);
                return JSON.parseObject(localCachedData, SkuVO.class);
            }
            log.info("本地缓存未命中, godsId: {}",goodsId);

            // 3. 查询redis缓存
            String cachedData = redisTemplate.opsForValue().get(cacheKey);
            if (!StringUtils.isBlank(cachedData)) {
                log.info("从Redis缓存获取活动优惠配置，goodsId: {}",goodsId);
                localCache.put(cacheKey,cachedData);
                return JSON.parseObject(cachedData, SkuVO.class);
            }

            log.info("Redis缓存未命中，查询数据库，goodsId: {}",goodsId);
            SkuVO skuVO = querySkuByGoodsId(goodsId);

            // 3. 将查询结果写入Redis缓存，设置过期时间为5分钟
            if (skuVO != null) {
                String jsonData = JSON.toJSONString(skuVO);
                redisTemplate.opsForValue().set(cacheKey, jsonData, 5, TimeUnit.MINUTES);
                localCache.put(cacheKey,jsonData);
                log.info("将活动优惠配置写入缓存，goodsId: {}", goodsId);

            }

            return skuVO;
        } catch (Exception e) {
            log.error("查询活动优惠配置缓存失败，goodsId: {}, 降级为直接查询数据库", goodsId, e);
            // 缓存异常时降级为直接查询数据库
            return querySkuByGoodsId(goodsId);
        }
    }

    /**
     * 清空本地缓存
     */
    public void clearLocalCache() {
        if (localCache != null) {
            localCache.invalidateAll();
            log.info("本地缓存已清空");
        }
    }

}
