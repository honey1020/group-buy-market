package cn.bugstack.test;

import cn.bugstack.domain.activity.adapter.repository.IActivityRepository;
import cn.bugstack.domain.activity.model.valobj.SkuVO;
import com.google.common.cache.Cache;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.LazyInitializationExcludeFilter;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.junit4.SpringRunner;

import javax.annotation.Resource;

@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class ApiTest {
    @MockBean
    private LazyInitializationExcludeFilter lazyInitializationExcludeFilter;

    @Resource
    private IActivityRepository activityRepository;


    @Resource(name = "localCache")
    private Cache<String, String> localCache;

    @Test
    public void test() {
        SkuVO skuVO = activityRepository.querySkuByGoodsIdWithRedisCache("9890001");
        System.out.println(skuVO);
    }

}
