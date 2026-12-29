# 국가 경계 데이터

위치를 갱신하면 서버가 좌표가 속한 국가를 찾아 `active_user_presence.coarse_region_code`에 저장한다(#452).
판별은 `direction/geo/CountryResolver`가 메모리에서 하며 좌표를 DB나 외부 API로 보내지 않는다(ADR-0009).

## 출처

| 항목 | 값 |
| --- | --- |
| 데이터 | Natural Earth `ne_10m_admin_0_map_units` v5.1.2 |
| 라이선스 | 퍼블릭 도메인 |
| 원본 SHA-256 | `57da82be755f4afccd8f3b14251bb2752f5df1395f47d2d86f817470c4a48862` |
| 서버 파일 | `src/main/resources/geo/country-boundaries.bin.gz` (2.6MB) |
| 서버 파일 SHA-256 | `4d029e51e7a4dcd8ac302e2c11b0849acd77d38ce2b8836eb2c41192acb425ec` |
| 국가 코드 | `ISO_A2_EH` 속성 |

50m 데이터는 뉴욕, 부산 해운대, 홍콩을 판별하지 못해 쓰지 않는다.

## 국가를 찾지 못하는 경우

다음 좌표는 계정의 `coarse_region_code`를 저장하고 위치 갱신은 성공한다.

- 바다와 해안선 밖. 가까운 국가를 찾지 않는다.
- 크림반도. 서버가 영유권을 판단하지 않도록 원본의 RU 다각형을 뺐다.
- 원본에 두 글자 국가 코드가 없는 구역. 한반도 DMZ, 북키프로스, 소말릴란드 등이 해당한다.
- 골란고원 UNDOF 구역. 원본의 `XD`는 ISO 국가 코드가 아니어서 뺐다.
- 코소보(`XK`). 경계는 있지만 `region_code`에 없다.

원본에 독도가 없어 두 섬을 감싸는 영역을 KR로 더했다. `region_code`에 있는 UM(미국령 군소 제도)은 원본에 별도 코드가 없다.
바티칸은 원본의 정밀도 때문에 일부 좌표가 IT로 판별된다.

## 데이터 갱신

1. Natural Earth 저장소의 해당 태그에서 `geojson/ne_10m_admin_0_map_units.geojson`을 내려받는다.
2. `scripts/build-country-boundaries.py`의 `SOURCE_SHA256`을 새 원본 값으로 바꾼다.
3. 아래 명령을 실행하고 이 문서의 표를 고친다.

```bash
python3 scripts/build-country-boundaries.py <원본.geojson> src/main/resources/geo/country-boundaries.bin.gz
```

4. `CountryResolverTest`를 실행한다. 지원 국가 목록과의 차이가 바뀌면 테스트가 실패한다.

파일이 없거나 손상되면 서버가 기동하지 않는다.
