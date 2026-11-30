package org.dromara.northstar.app.service;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.MultiIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.meta.IndicatorTypeInfo;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;

/**
 * 图表指标类型元数据服务：扫描 {@link ChartIndicatorType} 标注的指标类，
 * 自动生成自描述的类型元数据（多值属性来自接口，主副图归属来自探针实例的 placement()），
 * 新增指标只需在实现类上标注注解，无需额外注册。
 */
@Slf4j
@Service
public class IndicatorTypeService {

	private static final String SCAN_PACKAGE = "org.dromara.northstar.indicator";

	private volatile List<IndicatorTypeInfo> cache;

	/** 全部图表指标类型（主图在前，副图在后，同组按类型名排序） */
	public List<IndicatorTypeInfo> all() {
		if(cache == null) {
			synchronized (this) {
				if(cache == null) {
					cache = scan();
				}
			}
		}
		return cache;
	}

	/** 按类型查询（大小写不敏感） */
	public Optional<IndicatorTypeInfo> of(String type) {
		return type == null ? Optional.empty()
				: all().stream().filter(info -> info.type().equalsIgnoreCase(type.trim())).findFirst();
	}

	private List<IndicatorTypeInfo> scan() {
		ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(ChartIndicatorType.class));
		List<IndicatorTypeInfo> result = new ArrayList<>();
		scanner.findCandidateComponents(SCAN_PACKAGE).forEach(bd -> {
			try {
				Class<?> clazz = Class.forName(bd.getBeanClassName());
				ChartIndicatorType anno = clazz.getAnnotation(ChartIndicatorType.class);
				boolean multiValued = MultiIndicator.class.isAssignableFrom(clazz);
				IndicatorPlacement placement = Indicator.class.isAssignableFrom(clazz) || multiValued
						? probePlacement(clazz, anno)
						: anno.placement();
				result.add(new IndicatorTypeInfo(anno.type(), multiValued, anno.defaultParams().length,
						anno.defaultParams(), placement));
			} catch (Exception e) {
				log.warn("图表指标类型元数据生成失败，已跳过：{}", bd.getBeanClassName(), e);
			}
		});
		result.sort(Comparator.comparing((IndicatorTypeInfo info) -> info.placement() != IndicatorPlacement.MAIN)
				.thenComparing(IndicatorTypeInfo::type));
		return List.copyOf(result);
	}

	/** 探针实例化：用 (Contract, Interval, 参数...) 构造器与默认参数实例化，读取自描述的 placement */
	private IndicatorPlacement probePlacement(Class<?> clazz, ChartIndicatorType anno) throws Exception {
		int[] params = anno.defaultParams();
		for(Constructor<?> ctor : clazz.getConstructors()) {
			Class<?>[] types = ctor.getParameterTypes();
			if(types.length >= 2 && types[0] == Contract.class && types[1] == Interval.class
					&& types.length - 2 <= params.length) {
				Object[] args = new Object[types.length];
				args[0] = Contract.builder().build();
				args[1] = Interval.M1;
				for(int i = 2; i < types.length; i++) {
					// 注意不能用三元运算：两个分支同为装箱数值类型时会被按数值条件表达式拆箱统一成 Double
					if(types[i] == double.class) {
						args[i] = Double.valueOf(params[i - 2]);
					} else {
						args[i] = Integer.valueOf(params[i - 2]);
					}
				}
				Object probe = ctor.newInstance(args);
				return probe instanceof MultiIndicator multi
						? multi.lines().getFirst().placement()
						: ((Indicator) probe).placement();
			}
		}
		return anno.placement();
	}
}
