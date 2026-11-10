"""经验回放池：定长 FIFO，随机均匀采样。"""
import numpy as np


class ReplayBuffer:
    """存储转移样本及来源合约，按 numpy 数组分段存储以支持批量采样。"""

    def __init__(self, capacity, state_dim):
        self.capacity = capacity
        self.states = np.empty((0, state_dim), dtype=np.float32)
        self.actions = np.empty(0, dtype=np.int64)
        self.rewards = np.empty(0, dtype=np.float32)
        self.next_states = np.empty((0, state_dim), dtype=np.float32)
        self.dts = np.empty(0, dtype=np.float32)
        self.terminated = np.empty(0, dtype=np.float32)
        self.contract_idxs = np.empty(0, dtype=np.int64)

    def add(self, states, actions, rewards, next_states, dts, terminated, contract_idx=-1):
        """批量追加样本；超出容量时丢弃最旧的。"""
        if np.isscalar(contract_idx):
            contract_idxs = np.full(len(states), contract_idx, dtype=np.int64)
        else:
            contract_idxs = np.asarray(contract_idx, dtype=np.int64)
        self.states = np.concatenate([self.states, states])[-self.capacity:]
        self.actions = np.concatenate([self.actions, actions])[-self.capacity:]
        self.rewards = np.concatenate([self.rewards, rewards])[-self.capacity:]
        self.next_states = np.concatenate([self.next_states, next_states])[-self.capacity:]
        self.dts = np.concatenate([self.dts, dts])[-self.capacity:]
        self.terminated = np.concatenate([self.terminated, terminated])[-self.capacity:]
        self.contract_idxs = np.concatenate([self.contract_idxs, contract_idxs])[-self.capacity:]

    def __len__(self):
        return len(self.states)

    def sample(self, batch_size):
        idx = np.random.randint(0, len(self), size=batch_size)
        return (self.states[idx], self.actions[idx], self.rewards[idx],
                self.next_states[idx], self.dts[idx], self.terminated[idx])

    def distribution_stats(self):
        if len(self) == 0:
            return {"actions": {}, "contracts": {}, "terminatedRatio": 0.0}
        actions, action_counts = np.unique(self.actions, return_counts=True)
        contracts, contract_counts = np.unique(self.contract_idxs, return_counts=True)
        return {
            "actions": {str(int(k)): int(v) for k, v in zip(actions, action_counts)},
            "contracts": {str(int(k)): int(v) for k, v in zip(contracts, contract_counts)},
            "terminatedRatio": float(np.mean(self.terminated)),
        }

    def save(self, path):
        """先写临时文件再原子替换；合约来源用于训练数据分布诊断。"""
        import os
        path = str(path)
        tmp = path + ".tmp.npz"
        np.savez_compressed(tmp, states=self.states, actions=self.actions,
                            rewards=self.rewards, next_states=self.next_states,
                            dts=self.dts, terminated=self.terminated,
                            contract_idxs=self.contract_idxs)
        os.replace(tmp, path)

    def load(self, path):
        data = np.load(str(path))
        self.states = data["states"]
        self.actions = data["actions"]
        self.rewards = data["rewards"]
        self.next_states = data["next_states"]
        self.dts = data["dts"] if "dts" in data else np.ones_like(self.rewards)
        self.terminated = data["terminated"]
        self.contract_idxs = (data["contract_idxs"] if "contract_idxs" in data
                              else np.full(len(self.states), -1, dtype=np.int64))
