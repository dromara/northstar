<script setup lang="ts">
import { reset } from "@/api/user";
import { onMounted, onUnmounted } from "vue";
import { useRouter } from "vue-router";

defineOptions({
  name: "Reset"
});

const router = useRouter();
let timer;
onMounted(() => {
  timer = setTimeout(() => {
    router.push("/welcome");
  }, 3000);
  reset();
});

onUnmounted(() => {
  clearTimeout(timer);
});
</script>

<template>
  <h1 class="dark:!text-white">正在重置系统...</h1>
</template>
