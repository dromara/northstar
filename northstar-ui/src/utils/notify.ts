import { ElNotification } from "element-plus";

type notifyTypes = "info" | "success" | "warning" | "error";

interface NotifyOptions {
  /** 通知类型，可选 `info` 、`success` 、`warning` 、`error` ，默认 `info` */
  type?: notifyTypes;
  /** 显示时间，单位为毫秒。设为 `0` 则不会自动关闭，默认 `4500` */
  duration?: number;
  /** 是否显示关闭按钮，默认值 `true` */
  showClose?: boolean;
  /** 自定义类名 */
  customClass?: string;
  /** 标题 */
  title?: string;
  /** 内容 */
  message?: string;
  /** 位置，可选 `top-right` 、`top-left` 、`bottom-right` 、`bottom-left` ，默认 `top-right` */
  position?: "top-right" | "top-left" | "bottom-right" | "bottom-left";
  /** 偏移距离，默认 `0` */
  offset?: number;
}

/**
 * `Notification` 通知提示函数
 */
const notify = (message: string, options?: NotifyOptions): void => {
  const {
    type = "info",
    duration = 5000,
    showClose = true,
    customClass = "",
    title = "",
    position = "top-right",
    offset = 20
  } = options || {};

  ElNotification({
    type,
    message,
    duration,
    showClose,
    customClass,
    title,
    position,
    offset
  });
};

/**
 * 显示 info 通知
 */
notify.info = (message: string, options?: Omit<NotifyOptions, "type">): void => {
  notify(message, { ...options, type: "info" });
};

/**
 * 显示 success 通知
 */
notify.success = (message: string, options?: Omit<NotifyOptions, "type">): void => {
  notify(message, { ...options, type: "success" });
};

/**
 * 显示 warning 通知
 */
notify.warning = (message: string, options?: Omit<NotifyOptions, "type">): void => {
  notify(message, { ...options, type: "warning" });
};

/**
 * 显示 error 通知
 */
notify.error = (message: string, options?: Omit<NotifyOptions, "type">): void => {
  notify(message, { ...options, type: "error" });
};

/**
 * 关闭所有 `Notification` 通知
 */
const closeAllNotify = (): void => ElNotification.closeAll();

export { closeAllNotify, notify };
