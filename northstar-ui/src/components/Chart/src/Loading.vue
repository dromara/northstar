<template>
  <div class="chart-loading">
    <i class="circle1" />
    <i class="circle2" />
    <i class="circle3" />
  </div>
</template>

<style lang="scss">
.chart-loading {
  @keyframes loading-anim {
    0% {
      top: 0;
    }

    100% {
      margin-top: -2.2em;
    }
  }

  position: absolute;
  top: 0;
  left: 0;
  z-index: 50;
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: #1677ff;

  .circle1,
  .circle2,
  .circle3 {
    display: inline-block;
    width: 10px;
    height: 10px;
    pointer-events: none;
    background-color: currentcolor;
    border-radius: 50%;
    animation: loading-anim 0.8s ease-in-out alternate infinite;
  }

  .circle1 {
    animation-delay: 0.48s;
  }

  .circle2 {
    margin-right: 0.2em;
    margin-left: 0.2em;
    animation-delay: 0.32s;
  }

  .circle3 {
    animation-delay: 0.16s;
  }
}
</style>
