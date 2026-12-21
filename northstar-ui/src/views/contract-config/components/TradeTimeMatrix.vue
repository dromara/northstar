<script setup lang="ts">
import type { TimeSlot } from "types/contract-config";
import { computed, PropType } from "vue";
import { useI18n } from "vue-i18n";

const { t } = useI18n();

const props = defineProps({
  timeSlots: {
    type: Array as PropType<TimeSlot[]>,
    default: () => []
  },
  // 格子大小：small, medium
  size: {
    type: String as PropType<"small" | "medium">,
    default: "small"
  }
});

// 每30分钟为一个单元格，全天24小时 = 48个单元格
const TOTAL_SLOTS = 48;

// 格子尺寸配置
const cellSize = computed(() => {
  return props.size === "small"
    ? { width: 3, height: 16, gap: 1 }
    : { width: 4, height: 20, gap: 1 };
});

// 将时间转换为分钟数（从0点开始）
// 支持字符串格式 "09:00"、对象格式 { hour: 9, minute: 30 } 或数组格式 [9, 30]
const timeToMinutes = (time: string | any[] | any): number => {
  if (!time) return 0;

  // 如果是字符串格式 "09:00"
  if (typeof time === "string") {
    const [hours, minutes] = time.split(":").map(Number);
    return hours * 60 + minutes;
  }

  // 如果是数组格式 [21, 0]
  if (Array.isArray(time)) {
    const hours = time[0] ?? 0;
    const minutes = time[1] ?? 0;
    return hours * 60 + minutes;
  }

  // 如果是对象格式（Java LocalTime 对象序列化后的格式）
  if (typeof time === "object") {
    // 尝试常见的属性名
    const hours = time.hour ?? time.hours ?? time.HOUR ?? 0;
    const minutes = time.minute ?? time.minutes ?? time.MINUTE ?? 0;
    return hours * 60 + minutes;
  }

  return 0;
};

// 将分钟数转换为单元格索引
const minutesToSlotIndex = (minutes: number): number => {
  return Math.floor(minutes / 30);
};

// 将单元格索引转换为时间字符串
const slotIndexToTime = (index: number): string => {
  const minutes = index * 30;
  const hours = Math.floor(minutes / 60);
  const mins = minutes % 60;
  return `${hours.toString().padStart(2, "0")}:${mins.toString().padStart(2, "0")}`;
};

// 格式化时间显示（支持字符串格式 "09:00" 或数组格式 [9, 30]）
const formatTimeDisplay = (time: string | any[]): string => {
  if (!time) return "";

  if (typeof time === "string") {
    return time;
  }

  if (Array.isArray(time)) {
    const hours = (time[0] ?? 0).toString().padStart(2, "0");
    const minutes = (time[1] ?? 0).toString().padStart(2, "0");
    return `${hours}:${minutes}`;
  }

  return String(time);
};

// 检测是否为全天24小时运行（如币圈、外汇）
// 判断逻辑：
// 1. 开始时间等于结束时间
// 2. 或者跨夜且时间段几乎覆盖全天（结束时间略小于开始时间，差值小于30分钟）
const isAllDayTrading = (slot: TimeSlot): boolean => {
  const startMinutes = timeToMinutes(slot.start);
  const endMinutes = timeToMinutes(slot.end);

  // 开始时间等于结束时间，认为是全天
  if (startMinutes === endMinutes) return true;

  // 跨夜情况（如 8:00-7:59）
  if (endMinutes < startMinutes) {
    // 计算实际交易时长（跨夜）
    // 例如 8:00(480) 到 7:59(479) 跨夜，实际交易时长 = 24*60 - 480 + 479 = 1439分钟（接近24小时）
    const tradingDuration = 24 * 60 - startMinutes + endMinutes;
    // 如果交易时长超过23小时（1380分钟），认为是全天
    return tradingDuration >= 23 * 60;
  }

  return false;
};

// 检查某个单元格是否在开市时间内
const isTradingTime = (slotIndex: number): boolean => {
  if (!props.timeSlots || props.timeSlots.length === 0) return false;

  const slotStartMinutes = slotIndex * 30;
  const slotEndMinutes = slotStartMinutes + 30;

  return props.timeSlots.some(slot => {
    // 先检测是否为全天运行
    if (isAllDayTrading(slot)) {
      return true;
    }

    const startMinutes = timeToMinutes(slot.start);
    const endMinutes = timeToMinutes(slot.end);

    // 处理跨夜的情况（例如 21:00 - 02:30）
    if (endMinutes < startMinutes) {
      // 跨夜时段：从start到24:00，或从00:00到end
      return (
        (slotStartMinutes >= startMinutes && slotStartMinutes < 24 * 60) ||
        (slotEndMinutes > 0 && slotEndMinutes <= endMinutes)
      );
    }

    // 普通时段
    return slotStartMinutes < endMinutes && slotEndMinutes > startMinutes;
  });
};

// 获取当前单元格所属的交易时段信息（用于tooltip）
const getSlotInfo = (slotIndex: number): string => {
  if (!props.timeSlots || props.timeSlots.length === 0) {
    return t("contractConfig.noTimeSlots");
  }

  const slotStartMinutes = slotIndex * 30;
  const matchingSlot = props.timeSlots.find(slot => {
    // 全天运行
    if (isAllDayTrading(slot)) {
      return true;
    }

    const startMinutes = timeToMinutes(slot.start);
    const endMinutes = timeToMinutes(slot.end);

    if (endMinutes < startMinutes) {
      // 跨夜时段
      return (
        (slotStartMinutes >= startMinutes && slotStartMinutes < 24 * 60) ||
        (slotStartMinutes >= 0 && slotStartMinutes < endMinutes)
      );
    }

    return slotStartMinutes >= startMinutes && slotStartMinutes < endMinutes;
  });

  if (matchingSlot) {
    // 检测是否为全天运行
    if (isAllDayTrading(matchingSlot)) {
      return `${t("contractConfig.tradingTime")}: ${t("contractConfig.allDay")} (24H)`;
    }
    return `${t("contractConfig.tradingTime")}: ${formatTimeDisplay(matchingSlot.start)} - ${formatTimeDisplay(matchingSlot.end)}`;
  }

  // 找到最近的时段
  const currentTime = slotIndexToTime(slotIndex);
  return `${t("contractConfig.marketClosed")} (${currentTime})`;
};

// 计算矩阵的网格样式（一行48个格子）
const gridStyle = computed(() => {
  const { width, gap } = cellSize.value;
  return {
    display: "grid",
    gridTemplateColumns: `repeat(48, ${width}px)`,
    gap: `${gap}px`,
    width: "fit-content"
  };
});
</script>

<template>
  <div class="trade-time-matrix">
    <!-- 矩阵格子 -->
    <div class="matrix-grid" :style="gridStyle">
      <div
        v-for="slotIndex in 48"
        :key="slotIndex - 1"
        class="matrix-cell"
        :class="{ 'is-trading': isTradingTime(slotIndex - 1) }"
        :style="{
          width: `${cellSize.width}px`,
          height: `${cellSize.height}px`
        }"
      >
        <el-tooltip
          :content="getSlotInfo(slotIndex - 1)"
          placement="top"
          :show-after="200"
          effect="dark"
        >
          <div class="cell-inner" />
        </el-tooltip>
      </div>
    </div>
  </div>
</template>

<style scoped lang="scss">
.trade-time-matrix {
  display: inline-flex;
  flex-direction: column;
  align-items: flex-start;
  padding: 4px;

  .matrix-grid {
    .matrix-cell {
      position: relative;

      .cell-inner {
        width: 100%;
        height: 100%;
        cursor: pointer;
        background-color: var(--el-fill-color-darker);
        border-radius: 1px;
        transition: all 0.2s ease;

        &:hover {
          z-index: 10;
          box-shadow: 0 0 4px rgb(0 0 0 / 30%);
          transform: scale(1.3);
        }
      }

      &.is-trading .cell-inner {
        background-color: var(--el-color-success);

        &:hover {
          background-color: var(--el-color-success-light-3);
        }
      }
    }
  }
}
</style>
