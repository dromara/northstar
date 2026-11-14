package org.dromara.northstar.app.security;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import com.google.common.net.InetAddresses;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class MaliciousIPCollector {

	private ConcurrentMap<String, ConcurrentLinkedQueue<Long>> suspectIPMap = new ConcurrentHashMap<>(); 
	
	private static final long DAY = TimeUnit.DAYS.toMillis(1);
	
	private static final int MAX_REQ = 10;
	
	public void log(HttpServletRequest req) {
		String ip = req.getRemoteAddr();
		log.info("记录可疑IP：{}，路径：{}", ip, req.getRequestURI());
		if(isLoopback(ip)) {	// 本机回环地址不参与统计，避免本地调试或E2E测试被误封
			return;
		}
		suspectIPMap.computeIfAbsent(ip, _ -> new ConcurrentLinkedQueue<>());
		ConcurrentLinkedQueue<Long> cacheQ = suspectIPMap.get(ip);
		cacheQ.offer(System.currentTimeMillis());
		if(cacheQ.size() > MAX_REQ) {
			cacheQ.poll();
		}
	}
	
	public boolean shouldBlock(HttpServletRequest req) {
		String ip = req.getRemoteAddr();
		return suspectIPMap.containsKey(ip) 
				&& suspectIPMap.get(ip).size() == MAX_REQ
				&& System.currentTimeMillis() - suspectIPMap.get(ip).peek() < DAY;
	}
	
	private boolean isLoopback(String ip) {
		return InetAddresses.isInetAddress(ip) && InetAddresses.forString(ip).isLoopbackAddress();
	}
}
