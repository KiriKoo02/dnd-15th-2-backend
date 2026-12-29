/**
 * Created at: 2026-12-29T15:37:31+09:00
 * Source scenario: TEST-PLAN-GH-452-PRESENCE-COUNTRY-UNIT-001 through UNIT-007
 */
package com.dnd.qello.direction.geo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CountryResolverTest {

	private static final CountryResolver RESOLVER = new CountryResolver();

	@ParameterizedTest(name = "{0} -> {3}")
	@DisplayName("대표 도시, 국경 양쪽, 섬과 날짜변경선 근처 육지의 국가를 찾는다")
	@CsvSource({
			"서울, 37.5665, 126.9780, KR", "도쿄, 35.6812, 139.7671, JP", "뉴욕, 40.7580, -73.9855, US",
			"단둥, 40.1290, 124.3950, CN", "신의주, 40.0850, 124.4000, KP",
			"엘패소, 31.7619, -106.4850, US", "후아레스, 31.6904, -106.4245, MX",
			"제네바, 46.2044, 6.1432, CH", "안마스, 46.1930, 6.2350, FR",
			"제주, 33.4996, 126.5312, KR", "울릉도, 37.4845, 130.9057, KR", "백령도, 37.9670, 124.7170, KR",
			"독도 동도, 37.2394, 131.8695, KR", "독도 서도, 37.2420, 131.8650, KR",
			"호놀룰루, 21.3069, -157.8583, US", "카옌, 4.9224, -52.3135, GF",
			"피지 동경, -18.1416, 178.4419, FJ", "피지 서경, -16.8000, -179.9500, FJ"})
	void resolvesCountry(String place, double latitude, double longitude, String expected) {
		assertThat(RESOLVER.resolve(latitude, longitude)).as(place).contains(expected);
	}

	@ParameterizedTest(name = "{0}")
	@DisplayName("바다와 판별하지 않기로 한 지역은 빈 값이다")
	@CsvSource({"태평양, 0, -140", "동해, 38.5, 131.5", "심페로폴, 44.9521, 34.1024", "세바스토폴, 44.6054, 33.5220"})
	void returnsEmptyWithoutCountry(String place, double latitude, double longitude) {
		assertThat(RESOLVER.resolve(latitude, longitude)).as(place).isEmpty();
	}

	@Test
	@DisplayName("구멍 안의 다른 나라를 바깥 나라로 판별하지 않는다")
	void excludesEnclave() {
		assertThat(RESOLVER.resolve(-29.6, 28.2)).contains("LS");
		assertThat(RESOLVER.resolve(-29.1, 26.2)).contains("ZA");
	}

	@Test
	@DisplayName("위도와 경도의 끝값도 예외 없이 처리한다")
	void acceptsCoordinateLimits() {
		for (double latitude : new double[]{-90, 0, 90}) {
			for (double longitude : new double[]{-180, 0, 180}) {
				assertThatCode(() -> RESOLVER.resolve(latitude, longitude)).doesNotThrowAnyException();
			}
		}
	}

	@Test
	@DisplayName("경계 데이터와 지원 국가 목록의 차이는 문서에 적은 XK와 UM뿐이다")
	void matchesSeededCountriesExceptDocumentedCodes() throws IOException {
		Set<String> seeded = new TreeSet<>();
		String sql = new ClassPathResource("db/migration/V29__seed_country_region_code.sql")
				.getContentAsString(StandardCharsets.UTF_8);
		Pattern.compile("\\('([A-Z]{2})', NULL").matcher(sql).results().forEach(match -> seeded.add(match.group(1)));
		assertThat(seeded).hasSize(249);

		Set<String> missing = new TreeSet<>(seeded);
		missing.removeAll(RESOLVER.countryCodes());
		Set<String> unknown = new TreeSet<>(RESOLVER.countryCodes());
		unknown.removeAll(seeded);

		assertThat(missing).containsExactly("UM");
		assertThat(unknown).containsExactly("XK");
	}

	@Test
	@DisplayName("경계 데이터가 없거나 손상되면 생성에 실패한다")
	void rejectsMissingOrCorruptedBoundaries() throws IOException {
		byte[] payload;
		try (InputStream input = new GZIPInputStream(
				new ClassPathResource("geo/country-boundaries.bin.gz").getInputStream())) {
			payload = input.readAllBytes();
		}
		byte[] wrongMagic = payload.clone();
		wrongMagic[0] = 'X';
		byte[] wrongCode = payload.clone();
		wrongCode[8] = '1';

		assertThatThrownBy(() -> new CountryResolver(new ClassPathResource("geo/missing.bin.gz")))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("missing.bin.gz");
		assertThatThrownBy(() -> new CountryResolver(new ByteArrayResource(new byte[]{1, 2, 3})))
				.isInstanceOf(IllegalStateException.class);
		for (byte[] corrupted : new byte[][]{wrongMagic, wrongCode, Arrays.copyOf(payload, payload.length / 2),
				Arrays.copyOf(payload, payload.length + 1)}) {
			assertThatThrownBy(() -> new CountryResolver(new ByteArrayResource(gzip(corrupted))))
					.isInstanceOf(IllegalStateException.class);
		}
	}

	private static byte[] gzip(byte[] payload) throws IOException {
		ByteArrayOutputStream output = new ByteArrayOutputStream();
		try (GZIPOutputStream gzip = new GZIPOutputStream(output)) {
			gzip.write(payload);
		}
		return output.toByteArray();
	}
}
