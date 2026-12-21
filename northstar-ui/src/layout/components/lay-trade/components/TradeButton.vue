<script setup lang="ts">
const props = defineProps({
  price: {
    type: String,
    default: "0"
  },
  disabled: {
    type: Boolean,
    default: false
  },
  label: {
    type: String,
    default: ""
  },
  color: {
    type: String,
    default: "plain"
  }
});

const handleClick = e => {
  if (props.disabled) {
    e.stopPropagation();
  }
};
</script>

<template>
  <div
    class="ns-button"
    :class="[`type-${props.color}`, props.color === 'plain' ? 'reverse-color' : '']"
    :disabled="props.disabled"
    @click="handleClick"
  >
    <div class="ns-button__wrapper">
      <div class="ns-button__label ns-button--text-mid">
        <span>{{ props.price }}</span>
      </div>
      <div class="ns-button__divider" />
      <div class="ns-button__label ns-button--text-mid">
        <span>{{ props.label }}</span>
      </div>
    </div>
  </div>
</template>

<style>
.ns-button {
  display: flex;
  flex-direction: column;
  width: 100%;
  min-height: 50px;
  max-height: 120px;
  text-align: center;
  cursor: pointer;
  border-radius: 10px;
}

.ns-button[disabled="true"] {
  cursor: not-allowed;
  opacity: 0.5;
}

.ns-button:active:not([disabled="true"]) {
  opacity: 0.3;
}

.ns-button__wrapper {
  margin: 8px;
  pointer-events: none;
  user-select: none;
}

.ns-button__label {
  font-size: 14px;
}

.ns-button--text-mid {
  display: flex;
  align-items: center;
  justify-content: center;
}

.ns-button__divider {
  height: 1px;
  border-top: 1px solid gainsboro;
}

.reverse-color .ns-button__divider {
  border-top: 1px solid black;
}

.reverse-color {
  color: black;
  border-color: black;
}

.type-red {
  background-color: #d12414;
}

.type-green {
  background-color: #03816a;
}

.type-plain {
  background-color: gainsboro;
}
</style>
