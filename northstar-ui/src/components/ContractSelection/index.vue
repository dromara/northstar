<script setup lang="ts">
import metadataApi from "@/api/metadata";
import type { ContractSimpleInfo } from "types/northstar";
import { computed, ref, watch } from "vue";
import { useI18n } from "vue-i18n";

defineOptions({
  name: "ContractSelection"
});

const props = defineProps({
  modelValue: {
    type: Object as PropType<ContractSimpleInfo | ContractSimpleInfo[]>,
    default: null
  },
  channelType: {
    type: String,
    default: ""
  },
  subscribedOnly: {
    type: Boolean,
    default: false
  },
  multiple: {
    type: Boolean,
    default: false
  }
});
const { t } = useI18n();
const emit = defineEmits(["update:modelValue"]);
const selections = ref(props.modelValue);
const filteredContracts = ref<ContractSimpleInfo[]>([]);
const queryRef = ref("");
const loading = ref(false);
const productClass = ref<string>("");

const distinct = (arr: ContractSimpleInfo[], item: ContractSimpleInfo) => {
  if (!arr.some((csi: ContractSimpleInfo) => csi.id === item.id)) {
    arr.push(item);
  }
  return arr;
};

const filtering = (item: ContractSimpleInfo) =>
  !queryRef.value ||
  item.id.toLowerCase().includes(queryRef.value.toLowerCase()) ||
  item.name.toLowerCase().includes(queryRef.value.toLowerCase());

const visibleContracts = computed((): ContractSimpleInfo[] => {
  const partial = filteredContracts.value
    .filter(item => !productClass.value || productClass.value === item.unifiedSymbol.split("@")[2])
    .slice(0, 50);
  if (selections.value) {
    if (props.multiple) {
      const combindedArr = !!queryRef.value
        ? [...partial, ...selections.value]
        : [...selections.value, ...partial];
      return combindedArr.reduce(distinct, []);
    }
    const combindedArr = !!queryRef.value
      ? [...partial, selections.value]
      : [selections.value, ...partial];
    return combindedArr.filter(filtering).reduce(distinct, []);
  }
  return partial;
});

const searchBy = async query => {
  queryRef.value = query;
  if (!props.channelType) {
    return;
  }
  let queryFn = null;
  if (props.subscribedOnly) {
    queryFn = metadataApi.subContracts;
  } else {
    queryFn = metadataApi.contracts;
  }
  loading.value = true;
  queryFn(props.channelType, query).then((items: ContractSimpleInfo[]) => {
    filteredContracts.value = [...items];
    loading.value = false;
  });
};

watch(
  () => props.modelValue,
  val => (selections.value = val)
);

const updateValue = val => {
  emit("update:modelValue", val);
};

const productClassOptions = computed(() => {
  return [...new Set(filteredContracts.value.map(item => item.unifiedSymbol.split("@")[2]))];
});
</script>

<template>
  <el-select
    v-model="selections"
    filterable
    remote
    :multiple="props.multiple"
    :remote-method="searchBy"
    remote-show-suffix
    collapse-tags
    clearable
    :loading="loading"
    :placeholder="t('message.queryForContracts')"
    :title="t('message.queryForContracts')"
    value-key="unifiedSymbol"
    @change="updateValue"
  >
    <template
      v-if="filteredContracts.length > 0 && visibleContracts.length < filteredContracts.length"
      #header
    >
      <el-radio-group v-model="productClass" size="small">
        <el-radio-button
          v-for="(item, index) in productClassOptions"
          :key="index"
          :label="`${t('productClass.' + item.toLowerCase())}`"
          :value="item"
        />
      </el-radio-group>
    </template>
    <el-option
      v-for="(item, index) in visibleContracts"
      :key="index"
      :label="item.name"
      :value="item"
      :title="`${t('priceboard.symbol')}: ${item.symbol}`"
    />

    <template
      v-if="visibleContracts.length > 0 && visibleContracts.length < filteredContracts.length"
      #footer
    >
      <div class="text-center font-bold" style="opacity: 0.9">
        {{ t("message.tooManyRecords") }}
      </div>
    </template>
  </el-select>
</template>
