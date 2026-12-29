package com.dnd.qello.direction.geo;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.GZIPInputStream;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * 좌표가 속한 국가를 서버 메모리의 경계 데이터로 찾는다. 좌표를 DB나 외부로 보내지 않는다(ADR-0009).
 *
 * <p>
 * 데이터의 출처와 보정은 docs/country-boundaries.md에 있다. 좌표는 로그와 예외에 남기지 않는다.
 */
@Component
public class CountryResolver {

	private static final String BOUNDARIES = "geo/country-boundaries.bin.gz";
	// scripts/build-country-boundaries.py가 쓰는 파일 식별자 "QCB1".
	private static final int MAGIC = 0x51434231;
	private static final int COUNTRY_CODE_BYTES = 2;
	private static final int MIN_RING_POINTS = 4;
	private static final int MAX_COUNT = 1_000_000;
	private static final double SCALE = 1_000_000d;

	private final List<Area> areas;

	public CountryResolver() {
		this.areas = Bundled.AREAS;
	}

	CountryResolver(Resource boundaries) {
		this.areas = load(boundaries);
	}

	// 데이터가 없거나 손상되면 기동을 멈춘다. 그대로 켜지면 모든 위치가 계정 국가로 저장된다.
	private static List<Area> load(Resource boundaries) {
		try (InputStream raw = boundaries.getInputStream();
				DataInputStream input = new DataInputStream(new GZIPInputStream(raw, 1 << 16))) {
			return readAreas(input);
		} catch (IOException exception) {
			throw new IllegalStateException("국가 경계 데이터를 읽을 수 없습니다: " + boundaries.getDescription(), exception);
		}
	}

	/** 바다처럼 국가가 없는 좌표는 빈 값이다. */
	public Optional<String> resolve(double latitude, double longitude) {
		int x = (int) Math.round(longitude * SCALE);
		int y = (int) Math.round(latitude * SCALE);
		for (Area area : areas) {
			if (area.contains(x, y)) {
				return Optional.of(area.countryCode());
			}
		}
		return Optional.empty();
	}

	Set<String> countryCodes() {
		Set<String> codes = new TreeSet<>();
		areas.forEach(area -> codes.add(area.countryCode()));
		return codes;
	}

	private static List<Area> readAreas(DataInputStream input) throws IOException {
		if (input.readInt() != MAGIC) {
			throw new IOException("파일 형식이 다릅니다");
		}
		int count = readCount(input, 1);
		List<Area> areas = new ArrayList<>(count);
		for (int index = 0; index < count; index++) {
			areas.add(readArea(input));
		}
		if (input.read() != -1) {
			throw new IOException("끝에 알 수 없는 데이터가 있습니다");
		}
		return List.copyOf(areas);
	}

	private static Area readArea(DataInputStream input) throws IOException {
		char[] code = new char[COUNTRY_CODE_BYTES];
		for (int index = 0; index < code.length; index++) {
			code[index] = (char) input.readUnsignedByte();
			if (code[index] < 'A' || code[index] > 'Z') {
				throw new IOException("국가 코드가 두 글자 대문자가 아닙니다");
			}
		}
		int[][] rings = new int[readCount(input, 1)][];
		for (int index = 0; index < rings.length; index++) {
			rings[index] = readRing(input);
		}
		return Area.of(new String(code).intern(), rings);
	}

	private static int[] readRing(DataInputStream input) throws IOException {
		int[] ring = new int[readCount(input, MIN_RING_POINTS) * 2];
		int x = 0;
		int y = 0;
		for (int index = 0; index < ring.length; index += 2) {
			x += input.readInt();
			y += input.readInt();
			if (Math.abs(x) > 180 * SCALE || Math.abs(y) > 90 * SCALE) {
				throw new IOException("경계가 좌표 범위를 벗어났습니다");
			}
			ring[index] = x;
			ring[index + 1] = y;
		}
		if (ring[0] != x || ring[1] != y) {
			throw new IOException("닫히지 않은 경계가 있습니다");
		}
		return ring;
	}

	private static int readCount(DataInputStream input, int minimum) throws IOException {
		int count = input.readInt();
		if (count < minimum || count > MAX_COUNT) {
			throw new IOException("항목 수가 올바르지 않습니다");
		}
		return count;
	}

	// 바뀌지 않는 데이터라 JVM에서 한 번만 읽는다. 한 JVM에 Spring 컨텍스트가 여러 개여도 메모리를 나눠 쓴다.
	private static final class Bundled {
		private static final List<Area> AREAS = load(new ClassPathResource(BOUNDARIES));
	}

	/** 다각형 하나. rings는 바깥 경계와 구멍이며 각 배열은 경도, 위도를 번갈아 담는다. 단위는 백만분의 1도다. */
	private record Area(String countryCode, int minX, int minY, int maxX, int maxY, int[][] rings) {

		private static Area of(String countryCode, int[][] rings) {
			int[] xs = coordinates(rings[0], 0);
			int[] ys = coordinates(rings[0], 1);
			return new Area(countryCode, Arrays.stream(xs).min().orElseThrow(), Arrays.stream(ys).min().orElseThrow(),
					Arrays.stream(xs).max().orElseThrow(), Arrays.stream(ys).max().orElseThrow(), rings);
		}

		private static int[] coordinates(int[] ring, int offset) {
			int[] values = new int[ring.length / 2];
			for (int index = 0; index < values.length; index++) {
				values[index] = ring[index * 2 + offset];
			}
			return values;
		}

		// 점에서 동쪽으로 그은 선이 경계와 홀수 번 만나면 안쪽이다. 구멍 경계도 함께 세므로 구멍 안은 바깥이 된다.
		private boolean contains(int x, int y) {
			if (x < minX || x > maxX || y < minY || y > maxY) {
				return false;
			}
			boolean inside = false;
			for (int[] ring : rings) {
				for (int index = 2; index < ring.length; index += 2) {
					if (crosses(ring, index, x, y)) {
						inside = !inside;
					}
				}
			}
			return inside;
		}

		private static boolean crosses(int[] ring, int index, int x, int y) {
			int y1 = ring[index - 1];
			int y2 = ring[index + 1];
			if (y1 > y == y2 > y) {
				return false;
			}
			long x1 = ring[index - 2];
			long x2 = ring[index];
			long left = (x - x1) * (y2 - y1);
			long right = (x2 - x1) * (y - y1);
			return y2 > y1 ? left < right : left > right;
		}
	}
}
