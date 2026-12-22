# Infrastructure Build Report: D-7 (2단계)

> Created at: `2026-12-23`
> GitHub Issue: `#424`
> DESIGN-ID: `D-7` (`APPROVED_FOR_BUILD`, H-3·H-8)
> Branch: `infra/gh-424-close-plaintext-8080`
> Baseline commit: `29872678`
> 범위: 설계 §9의 2단계(8080 인바운드 삭제, app 루프백 게시, dev 세션 쿠키 `secure`, 문서)
> 테스트 계획: `docs/test-plans/gh-424-TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080.md` (인프라 실행 에이전트 몫은 TF-001~002)
> Status: 구현, 정적 검사, 테스트, 독립 검증 PASS. 사람이 하는 Plan·apply·배포·실환경 확인은 미실행.

## 0. 최종 상태 (AGENTS.md §11)

```yaml
status: PASS   # 구현과 로컬 검증 범위. 실환경 적용 완료를 뜻하지 않는다(§5)
issue_number: 424
task_id: GH-424
design_id: D-7
terraform_version: 1.17.3 (로컬)
provider_lock_sha256: cae430f2d73b5801824589bbbaa93699ccbc93f57e2b150e959903f4a391713b  # test-server root, 변경 없음
plan_sha256: NOT_GENERATED
created_resources: NOT_PLANNED (예상 0)
updated_resources: NOT_PLANNED (예상 0)
replaced_resources: NOT_PLANNED (예상 0)
deleted_resources: NOT_PLANNED (예상 1, 8080 인바운드 규칙)
cost_delta: 0 (예상)
```

## 1. 설계 요구사항 추적표

| 설계 절 | 요구사항 | 구현 위치 |
| --- | --- | --- |
| §9 2단계, H-3 | 8080 인바운드와 `SECURITY-EXCEPTION` 삭제, 443 규칙 유지 | `modules/app-server/main.tf` |
| R-7 | SG description 문자열 불변, 주석만 갱신 | 같은 파일 |
| §2, SEC-D7-02 | app 게시를 `127.0.0.1:8080` 하나로(`!override`) | `user_data.sh.tftpl` `tls_files()` |
| §2 effective 검증 | app 게시가 target 8080, published 8080, tcp, host_ip `127.0.0.1` 하나가 아니면 `ValueError` | 같은 파일 `verify_tls()` |
| H-8 | dev 세션 쿠키 `secure: true` | `application-dev.yml`, `AUTH_DESIGN.md` |
| §10, §11 | 2단계 순서, 확인 6·7, 롤백 | `test-server/README.md` |

## 2. 설계 대비 변경과 판단

| 항목 | 내용 |
| --- | --- |
| `allowed_ingress_cidr` 삭제 | 설계 §9에 없는 범위 추가(오케스트레이터 승인, `TASK.md`). 8080 규칙만 사용했다. `terraform.tfvars.example`에는 원래 항목이 없어 바꾸지 않았다 |
| `app_port` 변수 | 부팅 `compose.yaml`이 계속 쓰므로 유지했다. TLS 적용 호스트에서는 override가 게시를 대체해 이 값이 반영되지 않고, TLS를 적용한 적 없는 호스트의 rollback은 전체 주소 게시를 유지한다고 설명에 적었다. health check는 원래 8080 고정이다 |
| 부팅 base `compose.yaml` | 바꾸지 않았다. 부팅 배포는 도메인이 필수이고 app은 TLS override와 함께만 기동한다. TLS 없는 호스트의 rollback 동작(INT-006)도 유지한다 |
| rollback·1단계 호스트 갱신 | runtime 코드 변경이 필요 없다. rollback과 일반 배포 모두 `stage_tls`로 TLS 파일을 현재 템플릿에서 다시 만들고 effective 설정을 검증한 뒤 publish하며 app을 재생성한다 |
| `AUTH_DESIGN.md` 8.2 | 세션 쿠키 절 외에 "8080으로 직접 들어오는 연결" 서술도 갱신했다 |
| `outputs.tf` | `public_ip` 설명만 2단계 상태에 맞게 바꿨다(범위 추가, 오케스트레이터 승인, `TASK.md`). 자원 변경 없음 |
| CAA | README에 CAA 없이 진행하는 결정(#424)을 적었다 |

## 3. TF-002 정적 검사

```bash
grep -rn 'resource "aws_vpc_security_group_ingress_rule"\|resource "aws_security_group_rule"\|^ *ingress *{' \
  infra --include='*.tf' --exclude-dir=.terraform
grep -rnE '(from_port|to_port)[[:space:]]*=[[:space:]]*var\.app_port' infra --include='*.tf' --exclude-dir=.terraform
```

첫 명령 결과는 `infra/modules/app-server/main.tf:24`의 `aws_vpc_security_group_ingress_rule.https` 한 건이다.
두 번째 명령은 일치 항목이 없다(exit 1). PASS.

## 4. 실행한 검증

| 명령/검사 | 결과 |
| --- | --- |
| `terraform fmt -check -recursive` (infra) | PASS |
| `terraform init -backend=false`, `validate` (`modules/app-server`, `dev/test-server`, 임시 `TF_DATA_DIR`) | PASS |
| `terraform test` | PASS: app-server 5/5(TF-001 1건 포함), test-server 9/9 |
| Checkov 3.3.9(로컬 uv 캐시, CI와 같은 `--skip-check`) | Passed 531, Failed 0, Skipped 9. guideline 조회 SSL 오류 로그는 검사 결과와 무관 |
| TFLint v0.64.0(공식 릴리스 darwin_arm64, 오케스트레이터가 checksum 확인), `*.tf`가 있는 infra 디렉터리마다 `tflint --chdir` | PASS: 6개 디렉터리 모두 exit 0, `outputs.tf` 변경 뒤 재실행 |
| `.terraform.lock.hcl` | 변경 없음 |
| runtime 추출·`ast.parse`, 실제 `docker compose config`(v5.3.1) | app 게시 `127.0.0.1:8080->8080/tcp` 하나, caddy 443 하나, `verify_tls` 통과. `!override`를 뺀 파일과 1단계 형식 파일은 `ValueError` |
| runtime 모의 실행(가짜 aws·docker up·curl, 실제 compose config, 저장소 밖) | `29872678` runtime으로 만든 1단계 상태에서 2단계 일반 배포와 rollback 모두 루프백 하나, `pending.json` 없음. `!override` 없는 runtime은 배포 실패, `.env`·TLS 파일 바이트 불변 |
| user data 크기 | `base64gzip` 13,656자(gzip 약 10.2 KB). 16 KiB 이하. 변수는 placeholder 값으로 렌더 |
| `git diff --check`, `./harness check`, `npm run hooks:validate` | PASS |
| 단위·통합·mutation(별도 테스트 실행 에이전트) | PASS: 전체 단위 2066, 통합 1146, 실패 0. 표적 단위 3+20, 표적 통합 31. mutation 4건 감지. 상세는 [테스트 보고서](../tests/gh-424-TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080.md) |
| 호스트 버전 확인(사용자, 2026-12-23, 오케스트레이터 전달) | Docker Compose v2.29.7, Engine 25.0.16. `!override` 요구 버전 v2.24.4 이상 |
| 독립 검증(별도 검증 에이전트, 2026-12-23) | PASS. 보고서는 저장소 밖에 보관 |

## 5. 미실행 검증

| 항목 | 상태 | 이유와 영향 |
| --- | --- | --- |
| Compose v2.29.7의 `!override` 해석 | 미실행 | 로컬은 v5.3.1이다. 해석이 다르면 배포가 publish 전 validate에서 멈춘다 |
| Terraform plan | 미실행 | 사람이 보호된 workflow에서 실행한다. 예상 삭제 1, 그 밖 0 |
| apply, 배포 | 미실행 | 사람이 보호된 workflow에서 실행한다 |
| D-7 §10 확인 6·7, HTTPS 로그인 쿠키 `Secure` 속성 | 미실행 | apply·배포 뒤 사람이 확인한다 |

## 6. 위험

- 병합 직후 main push 자동 배포가 app을 루프백 게시로 바꾼다. 외부 평문 접속은 apply 전에 끊기므로 1단계
  HTTPS 확인은 병합 전에 끝나 있어야 한다.
- 2단계 이후 TLS 장애에는 평문 대체 경로가 없다. 평문 복귀는 revert와 예외 재승인이 필요하다.
- 2단계 이전 ref로 배포를 dispatch하면 이전 runtime이 전체 주소에 게시한다. apply 뒤에는 SG가 막는다.
- 호스트 Compose는 v2.29.7로 확인되어 `!override` 요구 버전을 만족한다(§4). v2.29.7의 실제 해석은 첫 배포에서
  처음 확인된다.
- 1단계 §10 확인 1~5, 8은 병합 전에 완료되어 #424에 기록되었다(2026-12-23, CAA 예외 포함):
  https://github.com/dnd-side-project/dnd-15th-2-backend/issues/424#issuecomment-7957874013
- 후속(범위 밖, 변경하지 않음): `src/main/java/com/dnd/qello/auth/config/SecurityConfiguration.java`(93행 부근)의
  "보안 그룹이 8080만 연다" 주석이 더 이상 맞지 않는다.
