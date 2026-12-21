import { defineStore } from "pinia";
import { store } from "..";
import { ref } from "vue";
import playbackApi from "@/api/playback";
import type { PlaybackStatusVO } from "types/northstar";
import { useGatewayStoreHook } from "./gateway";

const usePlaybackStore = defineStore("playbackStore", () => {
  const gatewayStore = useGatewayStoreHook();

  const playSpeed = ref(0);

  const playingTimestamp = ref(0);

  const playbackState = ref("");

  const stepInterval = ref("1m");

  // synchronized by SSE
  const updatePlaybackStatus = (status: PlaybackStatusVO) => {
    playSpeed.value = status.speed;
    playbackState.value = status.state;
    playingTimestamp.value = status.playingTimestamp;
  };

  // actively update
  const refreshStatus = () => {
    playbackApi.getStatus().then((status: PlaybackStatusVO) => {
      playSpeed.value = status.speed;
      playbackState.value = status.state;
      playingTimestamp.value = status.playingTimestamp;
    });
  };

  const preload = () => {
    playbackApi.preload();
  };

  const start = () => {
    playbackApi.start();
  };

  const pause = () => {
    playbackApi.pause();
  };

  const reset = () => {
    playbackApi.reset();
  };

  const playByStep = () => {
    playbackApi.playNext(stepInterval.value);
  };

  const setPlaySpeed = interval => {
    playbackApi.setSpeed(interval);
  };

  const syncTime = async () => {
    return playbackApi.setTime(playingTimestamp.value);
  };

  const isPlaybackAvailable = () => {
    return !!gatewayStore.getGateway("PLAYBACK");
  };

  return {
    playSpeed,
    playingTimestamp,
    playbackState,
    stepInterval,
    refreshStatus,
    updatePlaybackStatus,
    preload,
    start,
    pause,
    reset,
    playByStep,
    isPlaybackAvailable,
    setPlaySpeed,
    syncTime
  };
});

export function usePlaybackStoreHook() {
  return usePlaybackStore(store);
}
