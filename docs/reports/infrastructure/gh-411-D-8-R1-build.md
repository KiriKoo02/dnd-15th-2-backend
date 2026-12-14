# D-8-R1 구현 및 검증 보고서

> 2026-12-14 KST · [#411](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/411) · GH-411 · `infra/gh-411-clamav-scan-access-denied`
>
> [설계 rev 3](gh-411-D-8-R1.md) §12에서 G-H 구현과 로컬 검증을 승인했다. 실제 적용 및 운영 검증은 별도다.

## 1. 변경 범위

| 설계 | 변경 |
| --- | --- |
| §3.1, §3.2 | `infra/modules/app-server/antivirus/configure.sh`에서 정기 검사 unit과 의도 주석만 변경했다. `qello-av`, 단일 읽기 capability 및 `NoNewPrivileges`를 유지하고 `SecureBits=no-setuid-fixup`과 하드닝 지시어를 추가했다. |
| §11.1 | `infra/modules/app-server/tests/antivirus.tftest.hcl`에서 SSM 명령 배열의 unit 작성 횟수와 본문 45줄을 검사한다. |
| §8.1, §8.2 | [운영 문서](../../security/antivirus-operations.md) §2.1·2.5·2.6에 권한, SIGSYS 진단, 실행 중 cgroup 경로 조회와 판정 절차를 기록했다. |
| §12, §15 | `TASK.md`와 설계서에 승인 범위, 후속 초안, 호스트 실측과 잔여 검증을 연결했다. |

기존 검사 대상·제외 규칙, 감염 및 오류 판정, 시그니처 갱신, 자원 제한, IAM과 배포 절차는 유지했다. 변경된 SSM 내용은 아직 호스트에 적용되지 않았다.

## 2. 실행 증거

| 검사 | 결과 |
| --- | --- |
| `./harness infra-build --id D-8-R1` | CLI에 해당 하위 명령이 없어 종료 코드 2. 기존 D-8과 같이 아래 명령을 개별 실행하고 보고서를 직접 기록했다. |
| Terraform 1.17.3 | `fmt -check -recursive infra` 통과. app-server와 dev/test-server를 포함한 Terraform 디렉터리 6곳에서 `init -backend=false -lockfile=readonly`, `validate` 통과. app-server의 모의 공급자 `terraform test` 4건 통과. |
| 변조 검출 | 별도 복사본에서 SecureBits 누락, 빈 필터 추가, capability 추가, 실행 명령 접두사 변경, 중복 unit 작성의 5가지가 모두 예상대로 실패했다. 정상 소스는 유지했다. |
| 쉘·문서 | `bash -n`, ShellCheck 0.12.0 통과. 빈 줄, SSM 치환 시작 기호, 실행 추적 설정 없음. |
| TFLint 0.64.0 | CI 버전으로 Terraform 디렉터리 6개 통과. |
| Checkov 3.3.9 | CI와 같은 기존 검사 제외 설정으로 527건 통과, 실패 0, 기존 제외 9, 파싱 오류 0. 외부 가이드·BC ID 매핑 조회에 TLS 인증서 경고가 있었다. 인증서 검증은 유지했고 새 예외는 추가하지 않았다. |
| 독립 검증 | 별도 검증자가 변경 파일 3개와 승인된 unit을 대조하고 격리한 Terraform 데이터 디렉터리에서 두 모듈의 초기화·검증, 모의 테스트 4건, 셸과 공백 검사를 재실행해 통과했다. |
| 저장소 | `./harness check`, `npm run hooks:validate`, `git diff --check` 통과. `./harness pr-ready --project-tests` 재실행 통과. JUnit XML 기준 단위 2,065건·통합 1,143건·규칙 26건, 실패·건너뜀 0건. |

첫 `pr-ready` 실행에서는 Python의 `yaml` 모듈이 없어 `PushSecretDeploymentIntegrationTest` 28건이 모두 같은 오류로 실패했다. CI와 동일한 Python 3.13, PyYAML 6.0.3 임시 환경에서 전체 명령을 다시 실행해 통과했다. 테스트 코드, 제한 시간, Gradle 설정은 변경하지 않았다. 기존 Gradle 설정에 따라 테스트 소스의 Checkstyle 두 태스크는 SKIPPED로 표시됐다.

### 로컬 실행 재현

외부 네트워크와 호스트 디렉터리 공유가 없는 일회성 AL2023 컨테이너(`--privileged`, 사설 cgroup namespace)에서 systemd를 PID 1로 구동했다. LinuxKit 6.12 aarch64, systemd 252.23, ClamAV 1.4.7을 사용했다. 로컬의 기존 정지 컨테이너에서 서명 DB와 테스트 자료를 복사했다. 서버 파일을 복사하지 않았다.

| 입력 | 결과 |
| --- | --- |
| 기존 unit, 표식 포함 더미 4개 | 검사 0, 오류 4, exit 2, 기록 `error` |
| G-H, 같은 더미 4개 | 검사 4, 표식 2, 오류 0, exit 1, 기록 `infected` |
| G-H, 정상 더미 2개 | 검사 2, 탐지 0, 오류 0, exit 0, 기록 `clean` |
| G-H, 실제 서명과 EICAR 테스트 문자열 | 검사 10,440, 탐지 1, 오류 0, exit 1, 기록 `infected`, 108.740초 |
| G-H, 실제 서명과 정상 트리 | 검사 10,453, 탐지 0, 오류 0, exit 0, 기록 `clean`, `last-ok` 시각 일치, 120.369초 |

더미 재현은 래퍼에서 검사 경로와 DB만 테스트 자료로 바꿨다. 실제 서명 검사에는 구현한 검사 unit·래퍼·기록 스크립트를 그대로 사용했다. 정상 트리에서는 EICAR 표식을 검사 대상 트리에서 분리했다. `systemd-analyze verify`를 통과했다. 탐지 사례의 systemd 실패 상태는 종료 코드 1을 유지한 결과다. 정상 종료 판단에는 검사 요약과 오류 수, 상태 기록을 모두 사용했다.

설계 §2.4의 기존 격리 검증을 더미 대상으로 반복했다. 실행 신원 1건과 동작 28건을 비교했다. 진단용 unit에서만 차단 시 EPERM을 반환하도록 했다. 기존 설정에서 19개, G-H에서 24개 동작이 차단됐다. 확인 대상인 신규 소켓 생성, io_uring, keyring, 사용자 namespace 및 다른 사용자 프로세스 노출 제한 등은 설계 표와 일치했다. 허용된 4개 동작에는 더미 프로세스에 대한 단순 핸들 생성 등도 포함된다. 시그널 전달은 시험하지 않았다. 실제 스캔은 기본 필터 동작으로 수행했다.

## 3. 적용 전후에 남은 검증

- **BLOCKED** — 승인된 보호 workflow의 실제 plan과 적용 후 호스트 검증이 남아 있다. 로컬 테스트는 AWS에 연결하지 않았다. plan 해시는 없고 예상 수량은 추가 0, 변경 2, 교체 0, 삭제 0이다. 교체·삭제나 IAM 변경이 발견되면 중단한다.
- 공급자 lock SHA-256은 app-server `22d2f1d8361a9fed31e855021ba7d7ee2659a3fe11c95399221682078632978b`, test-server `cae430f2d73b5801824589bbbaa93699ccbc93f57e2b150e959903f4a391713b`이다.
- 변경 전 CPU 실측으로는 고정비 증분이 없고 현재 부하에서 CPU 초과 과금 가능성이 낮다. 변경 후 검사 시간과 앱 영향은 미측정이다. 시작 직후 가용 메모리가 53 MiB까지 줄었다. 9회차 기존 검사는 21분 1초 뒤 오류 7,941건으로 종료됐다. 상세 측정은 설계 §15.1에 기록했다.
- PR 리뷰 및 보호 workflow 승인 후 사람이 설계 §11.3에 따라 호스트 설정, 오류·감염 0, 새 `clean` 및 `scan_last_ok`, 검사 종료 후 association Success를 확인하고 §15.2에 자원 측정값을 남긴다. 담당자 대리 수락과 예외 만료일도 점검한다.
- 호환성 문제는 §9.1의 복구 절차를 따른다. 변경을 되돌리는 PR과 보호 workflow를 거치면 기존 검사 오류도 돌아온다. 검사 범위 축소나 오류 무시는 허용하지 않는다.
