package org.dromara.northstar.indicator.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RingArrayTest {

	private RingArray<Integer> ringArray;

    @BeforeEach
    void setUp() {
        ringArray = new RingArray<>(5);
    }

    @Test
    void testGet() {
        assertNull(ringArray.get());
        ringArray.update(1, false);
        assertEquals(1, ringArray.get().intValue());
        ringArray.update(2, true);
        assertEquals(2, ringArray.get(0).intValue());
        assertEquals(1, ringArray.get(-1).intValue());
    }

    @Test
    void testUpdate() {
        assertFalse(ringArray.update(1, false).isPresent());
        Optional<Integer> oldVal = ringArray.update(2, true);
        assertFalse(oldVal.isPresent());
        oldVal = ringArray.update(3, true);
        assertTrue(oldVal.isPresent());
        assertEquals(2, oldVal.get().intValue());
    }

    @Test
    void testToArray() {
    	RingArray<Num> ringArray = new RingArray<>(5);
    	assertThat(ringArray.toArray()).hasSize(5);
    	assertThat(ringArray.size()).isZero();
    	long t = 0L;
    	Num n1 = Num.of(1, t++);
    	Num n2 = Num.of(2, t++);
    	Num n3 = Num.of(3, t++);
        ringArray.update(n1, false);
        ringArray.update(n2, false);
        ringArray.update(n3, false);
        Num[] expected = new Num[] {n3, n2, n1, null, null};
        assertArrayEquals(expected, ringArray.toArray());
    }

    @Test
    void testSize() {
        assertEquals(0, ringArray.size());
        ringArray.update(1, false);
        assertEquals(1, ringArray.size());
        ringArray.update(2, true);
        assertEquals(2, ringArray.size());
    }
    
	@Test
	void test() {
		int[] sample = new int[] {10, 11, 12, 13, 14, 15};
		RingArray<Object> ring = new RingArray<>(4);
		for(int i=0; i<sample.length; i++) {
			for(int j=0; j<3; j++) {
				ring.update(sample[i] + (ThreadLocalRandom.current().nextBoolean() ? 1 : -1) * ThreadLocalRandom.current().nextInt(3), true);
			}
			ring.update(sample[i], false);
		}
		
		assertThat(ring.get()).isEqualTo(15);
		assertThat(ring.get(0)).isEqualTo(15);
		assertThat(ring.get(1)).isEqualTo(12);
		assertThat(ring.get(2)).isEqualTo(13);
		assertThat(ring.get(-2)).isEqualTo(13);
		assertThat(ring.get(-1)).isEqualTo(14);
		
		assertThat(ring.update(16, true)).hasValue(12);
		assertThat(ring.update(16, false)).hasValue(16);
		assertThat(ring.update(17, false)).hasValue(13);
	}

	
	@Test
	void test1() {
		int[] sample = new int[] {10, 11, 12, 13, 14, 15};
		RingArray<Object> ring = new RingArray<>(4);
		for(int i=0; i<sample.length; i++) {
			ring.update(sample[i], false);
		}
		
		assertThat(ring.get()).isEqualTo(15);
		assertThat(ring.get(0)).isEqualTo(15);
		assertThat(ring.get(1)).isEqualTo(12);
		assertThat(ring.get(2)).isEqualTo(13);
		assertThat(ring.get(-2)).isEqualTo(13);
		assertThat(ring.get(-1)).isEqualTo(14);
	}
	
	

	@Test
	void testCloneEmpty() {
		RingArray<Integer> copy = ringArray.clone();
		assertThat(copy.length()).isEqualTo(ringArray.length());
		assertThat(copy.size()).isZero();
		assertThat(copy.toArray()).containsOnlyNulls();
		assertThat(copy.toList()).isEmpty();
	}
	
	@Test
	void testCloneMatchesSourceState() {
		ringArray.update(1, false);
		ringArray.update(2, true);
		ringArray.update(3, true);
		
		RingArray<Integer> copy = ringArray.clone();
		assertThat(copy.length()).isEqualTo(ringArray.length());
		assertThat(copy.size()).isEqualTo(ringArray.size());
		assertThat(copy.toArray()).isEqualTo(ringArray.toArray());
		assertThat(copy.toList()).isEqualTo(ringArray.toList());
		assertThat(copy.get()).isEqualTo(ringArray.get());
		assertThat(copy.get(-1)).isEqualTo(ringArray.get(-1));
		assertThat(copy.get(1)).isEqualTo(ringArray.get(1));
	}
	
	@Test
	void testCloneContinuesSameBehavior() {
		ringArray.update(1, false);
		ringArray.update(2, true);
		ringArray.update(3, true);
		
		RingArray<Integer> copy = ringArray.clone();
		// 克隆后的更新序列与源对象一致，说明游标位置与更新标记都被正确复制
		ringArray.update(4, true);
		copy.update(4, true);
		assertThat(copy.get()).isEqualTo(ringArray.get());
		assertThat(copy.get(-1)).isEqualTo(ringArray.get(-1));
		assertThat(copy.toArray()).isEqualTo(ringArray.toArray());
		
		ringArray.update(5, false);
		copy.update(5, false);
		assertThat(copy.toArray()).isEqualTo(ringArray.toArray());
	}
	
	@Test
	void testCloneIsIndependent() {
		ringArray.update(1, false);
		ringArray.update(2, true);
		
		RingArray<Integer> copy = ringArray.clone();
		// 修改副本不影响源对象
		copy.update(100, true);
		assertThat(copy.get()).isEqualTo(100);
		assertThat(ringArray.get()).isEqualTo(2);
		// 修改源对象不影响副本
		ringArray.update(200, true);
		assertThat(ringArray.get()).isEqualTo(200);
		assertThat(copy.get()).isEqualTo(100);
		assertThat(copy.toArray()).isNotEqualTo(ringArray.toArray());
	}

	/**
	 * 并发回归：单写者顺序写入递增值 + 多读者并发读取快照，
	 * 要求全程无异常，且每个读快照（toList）都是严格递增序列——
	 * 若读写方法未同步，读者会拿到横跨两次写入的撕裂快照（相邻值重复或回退）
	 */
	@Test
	void testConcurrentReadWriteConsistency() throws InterruptedException {
		final int capacity = 8;
		final int total = 50_000;
		RingArray<Integer> ring = new RingArray<>(capacity);
		List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

		Thread writer = Thread.ofVirtual().start(() -> {
			try {
				for (int i = 0; i < total; i++) {
					ring.update(i, false);
				}
			} catch (Throwable t) {
				errors.add(t);
			}
		});
		List<Thread> readers = IntStream.range(0, 4).mapToObj(k -> Thread.ofVirtual().start(() -> {
			try {
				for (int i = 0; i < total / 2; i++) {
					List<Integer> snapshot = ring.toList();
					for (int j = 1; j < snapshot.size(); j++) {
						if (snapshot.get(j) <= snapshot.get(j - 1)) {
							errors.add(new AssertionError("读到撕裂快照（非严格递增）：" + snapshot));
							break;
						}
					}
					ring.get();
					ring.toArray();
					ring.clone();
				}
			} catch (Throwable t) {
				errors.add(t);
			}
		})).toList();

		writer.join();
		for (Thread reader : readers) {
			reader.join();
		}

		assertThat(errors).isEmpty();
		// 单写者顺序写入，环内应是最后 capacity 个连续值
		assertThat(ring.get()).isEqualTo(total - 1);
		assertThat(ring.get(1)).isEqualTo(total - capacity);
		assertThat(ring.toList())
				.containsExactly(total - 8, total - 7, total - 6, total - 5, total - 4, total - 3, total - 2, total - 1);
	}

	/**
	 * 并发回归：多线程混合调用 update（稳定/不稳定标志交错）与读取操作，
	 * 不约束最终顺序，但要求不抛出任何异常、对象始终处于可用状态
	 */
	@Test
	void testConcurrentMixedOperationsDoNotThrow() throws InterruptedException {
		final int capacity = 16;
		RingArray<Integer> ring = new RingArray<>(capacity);
		List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

		List<Thread> threads = IntStream.range(0, 8).mapToObj(k -> Thread.ofVirtual().start(() -> {
			try {
				for (int i = 0; i < 5_000; i++) {
					ring.update(i, i % 2 == 0);
					ring.get();
					ring.toList();
					if (i % 100 == 0) {
						ring.clone();
					}
				}
			} catch (Throwable t) {
				errors.add(t);
			}
		})).toList();
		for (Thread thread : threads) {
			thread.join();
		}

		assertThat(errors).isEmpty();
		assertThat(ring.size()).isEqualTo(capacity);
	}

}
