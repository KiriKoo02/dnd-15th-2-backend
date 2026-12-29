/**
 * Created at: 2026-12-29T15:39:05+09:00
 * Source scenario: TEST-PLAN-GH-452-PRESENCE-COUNTRY-INT-007
 */
package com.dnd.qello;

import java.time.Duration;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.dnd.qello.direction.geo.CountryResolver;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("performance")
class CountryResolverPerformanceIntegrationTest {

	private static final int SAMPLES = 10_000;

	@Test
	@DisplayName("국가 판별 p95는 5ms 이하이고 경계 데이터의 상주 메모리는 64MB 이하다")
	void staysWithinApprovedBudget() {
		// 데이터는 JVM에서 한 번만 읽으므로 첫 생성을 측정한다. 클래스 로딩에 쓴 메모리도 포함된다.
		long before = usedHeapAfterGc();
		long loadStarted = System.nanoTime();
		CountryResolver resolver = new CountryResolver();
		long loadNanos = System.nanoTime() - loadStarted;
		long retained = usedHeapAfterGc() - before;

		measure(resolver, new Random(1));
		long[] nanos = measure(resolver, new Random(452));
		Arrays.sort(nanos);
		long p50 = nanos[SAMPLES / 2];
		long p95 = nanos[SAMPLES * 95 / 100];
		System.out.printf("country-resolver load=%dms retained=%.1fMB p50=%.1fus p95=%.1fus max=%.1fus%n",
				loadNanos / 1_000_000, retained / 1048576.0, p50 / 1000.0, p95 / 1000.0, nanos[SAMPLES - 1] / 1000.0);

		assertThat(Duration.ofNanos(p95)).isLessThanOrEqualTo(Duration.ofMillis(5));
		assertThat(retained).isLessThanOrEqualTo(64L * 1024 * 1024);
		assertThat(resolver.resolve(37.5665, 126.9780)).contains("KR");
	}

	private static long[] measure(CountryResolver resolver, Random random) {
		long[] nanos = new long[SAMPLES];
		for (int index = 0; index < SAMPLES; index++) {
			double latitude = random.nextDouble(-60, 80);
			double longitude = random.nextDouble(-180, 180);
			long started = System.nanoTime();
			resolver.resolve(latitude, longitude);
			nanos[index] = System.nanoTime() - started;
		}
		return nanos;
	}

	private static long usedHeapAfterGc() {
		for (int attempt = 0; attempt < 3; attempt++) {
			System.gc();
		}
		Runtime runtime = Runtime.getRuntime();
		return runtime.totalMemory() - runtime.freeMemory();
	}
}
