<script setup lang="ts">
import { ref, type PropType } from "vue";

export interface IndicatorLineStyleVO {
  name: string;
  color: string;
  size: number;
}

const props = defineProps({
  lines: {
    type: Array as PropType<IndicatorLineStyleVO[]>,
    default: () => []
  }
});
const emit = defineEmits(["change"]);
const lines = ref<IndicatorLineStyleVO[]>(props.lines.map(item => ({ ...item })));

const handleChange = (line: IndicatorLineStyleVO) => {
  emit("change", { ...line });
};

const handleDblClick = e => {
  e.preventDefault();
  e.stopPropagation();
};
</script>
<template>
  <div class="indicator-style-settings" @dblclick="handleDblClick">
    <div v-for="(item, i) in lines" :key="item.name" class="w-full flex items-center mb-2">
      <span class="line-name text-xs">{{ item.name }}</span>
      <el-color-picker v-model="lines[i].color" size="small" @change="handleChange(lines[i])" />
      <!-- 宽度与弹窗内容区（272px）精确匹配：名称80 + 色块24 + 间距12 + 输入框156，保证弹窗左右留白相等 -->
      <el-input-number
        v-model="lines[i].size"
        class="ml-3"
        style="width: 156px"
        size="small"
        :min="1"
        :max="6"
        @change="handleChange(lines[i])"
      />
    </div>
  </div>
</template>

<style lang="scss" scoped>
.indicator-style-settings {
  width: 100%;
  max-height: 50vh;
  overflow-y: auto;
}

.line-name {
  width: 72px;
  margin-right: 8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>

<!-- ElMessageBox 的 message 包装层（.el-message-box__prompt）是 flex 子项，
     默认按内容收缩导致组件撑不满弹窗；仅对本弹窗让其占满内容宽度 -->
<style lang="scss">
.indicator-style-settings-box .el-message-box__prompt {
  flex: 1;
}
</style>
