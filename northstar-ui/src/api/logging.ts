import { http } from "@/utils/http";

const tailLog = offset => {
  return http.request("get", `/logging/tail/${offset}`);
};

const tailModuleLog = (offset, moduleName) => {
  return http.request("get", `/logging/tail/${offset}/${moduleName}`);
};

const setLevel = level => {
  return http.request("put", `/logging/setLevel/${level}`);
};

const setModuleLevel = (level, moduleName) => {
  return http.request("put", `/logging/setLevel/${level}/${moduleName}`);
};

export default {
  tailLog,
  tailModuleLog,
  setLevel,
  setModuleLevel
};
