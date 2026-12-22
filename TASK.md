# GitHub Issue #424 Task Contract

> Generated at: `2026-12-23T00:40:07+09:00`
>
> 이 파일은 현재 작업 브랜치의 계약이다. 저장소 전역 정책은 `AGENTS.md`를
> 따른다.

## Work gate

- Title: `test-server 평문 8080 포트 차단과 app 루프백 게시(D-7 2단계)`
- GitHub Issue: [#424](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/424)
- Project: Qello Backend Roadmap #141 · P0 · In Progress · Infrastructure · Sprint 미지정. Project 초안 없이 이슈를 만들어 추가했다(2026-12-23 사용자 승인).
- Branch: `infra/gh-424-close-plaintext-8080`
- Base branch: `main` (분기 시 `origin/main` `29872678`)
- DESIGN-ID: [D-7](docs/reports/infrastructure/gh-394-D-7.md) · Terraform · 설계 상태 `APPROVED_FOR_BUILD`(@tkv00, 2026-12-04, H-1~H-8 추천안 승인). 이 작업은 §9의 2단계 행만 구현한다.
- H-8 2단계 결정: 2026-12-23 사용자(Byuntil)가 dev 세션 쿠키 `secure`를 `true`로 바꾸는 추천안을 선택했다.
- 클라이언트 주소: 2026-12-23 사용자가 프론트엔드·앱의 서버 주소를 HTTPS로 바꾸라고 공지했고 반영됐다고 확인했다.
- CAA 예외: 2026-12-23 D-7 §10 확인 1에서 CAA 레코드가 없음을 확인했다. DNS 업체(호스팅KR)가 CAA 타입을 지원하지 않아 사용자(Byuntil)가 CAA 없이 진행하기로 결정했다. 남는 위험은 다른 인증 기관도 이 도메인의 인증서를 발급할 수 있다는 점이다.
- 호스트 Compose: 2026-12-23 사용자가 서버에서 Docker Compose v2.29.7, Docker Engine 25.0.16을 확인했다. `!override`에 필요한 v2.24.4 이상이다.
- 테스트 계획: 2026-12-23T00:54:31+09:00 Byuntil이 승인했다.
- 역할: 이슈·PR 작성 KiriKoo02, PR 승인·Environment 승인·적용 Byuntil(#413 D-8-R2 §12 R4와 같은 배치). 두 계정의 사용자는 서로 다르다.

## Objective

8080 평문 공개 보안 예외(#229 D-3 S-1)가 2026-12-31에 만료되기 전에 D-7 2단계로 8080 인바운드 규칙을 삭제하고, app을 호스트 루프백에만 게시하고, dev 세션 쿠키에 `Secure`를 켠다.

## Scope

Terraform·runtime·설정·문서(설계 §9 2단계 행, H-3, H-8):

- `infra/modules/app-server/main.tf`: 8080 인바운드 규칙과 `SECURITY-EXCEPTION` 주석 삭제
- `infra/modules/app-server/user_data.sh.tftpl`: 배포 runtime의 app 게시를 `127.0.0.1:8080`으로 변경(정상 배포와 rollback 공통)
- `infra/modules/app-server/variables.tf`: `app_port` 설명의 평문 공개 서술 갱신. 8080 규칙만 쓰던 `allowed_ingress_cidr` 삭제
- `infra/environments/dev/test-server/{main,variables}.tf`, `terraform.tfvars.example`: `allowed_ingress_cidr` 전달·선언·예시 삭제(쓰는 곳이 없어지면 TFLint 미사용 선언 규칙에 걸린다. AWS 자원 변경 없음, 2026-12-23 오케스트레이터 판단으로 범위에 추가)
- `infra/modules/app-server/tests/ingress.tftest.hcl`(신규): 443 규칙 유지 mock test. 기존 Terraform 테스트에는 8080 규칙 검사가 없다
- `infra/environments/dev/test-server/outputs.tf`: `public_ip` 설명만 2단계 상태에 맞게 갱신(자원 변경 없음, 2026-12-23 오케스트레이터 판단으로 범위에 추가)
- `src/main/resources/application-dev.yml`: `server.servlet.session.cookie.secure: true`, 8080 평문 공개 주석 갱신
- `docs/product/AUTH_DESIGN.md`: 세션 쿠키 절의 dev `false` 서술 갱신
- `infra/environments/dev/test-server/README.md`: 8080 규칙 설명, 2단계 상태, 롤백 서술 갱신
- `docs/reports/infrastructure/gh-424-D-7-stage2-build.md`: 구현·검증 보고서

테스트(D-7 H-6, [테스트 계획](docs/test-plans/gh-424-TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080.md) 승인 후 변경):

- `src/test/java/com/dnd/qello/config/OperatorSessionDefaultsTest.java`: dev 쿠키 `secure` 기대값
- `src/test/java/com/dnd/qello/infrastructure/PushSecretEncodingTest.java`: runtime `verify_tls`의 app 게시 검사
- `src/integrationTest/java/com/dnd/qello/infrastructure/PushSecretDeploymentIntegrationTest.java`: app 루프백 게시, 1단계 호스트 갱신, rollback·TLS 실패 뒤 루프백 유지

## Explicit exclusions

- 운영 환경 TLS(D-7 §12), 443 인바운드 범위, Caddy 설정, 인증서 발급 방식, dev health 상세 노출 설정 변경
- IAM, DB, 네트워크 모듈, bootstrap, `deploy-test-server.yml`, 보호 apply workflow 변경
- 2026-12-31 이후 예외 연장
- 인프라 apply, 배포, 프로덕션 변경은 별도 승인 없이는 실행하지 않는다. 실환경 Plan·적용·배포는 사람이 보호된 GitHub Actions에서만 진행한다.
- Secret, 계정 식별자, 서버 주소, 도메인, 토큰, `.env` 값은 기록하지 않는다.

## Ownership

| Area | Owner | Required review |
| --- | --- | --- |
| 작업 계약, 테스트 계획, 검토 | 오케스트레이터(이 세션) | 사람 승인 |
| Terraform·runtime·설정·문서·테스트 구현 | 별도 실행 에이전트(infrastructure-executor) | 구현자와 독립된 검증자, PR 리뷰 |
| 1단계 §10 확인, 실환경 Plan·적용·배포, 2단계 §10 확인 | Byuntil | PR 최종 커밋 승인, Environment 승인, 단계별 증거 |

## Existing user-owned changes

- 작업 시작 시 `git status --short`는 비어 있었다. 별도 worktree에서 작업하며 메인 체크아웃(#413 브랜치)과 #418 worktree는 건드리지 않는다.

## Validation

```bash
terraform fmt -check -recursive
terraform init -backend=false && terraform validate   # 모듈·test-server 스택
terraform test                                         # mock provider
tflint
checkov
./harness check
./harness pr-ready --project-tests
npm run hooks:validate
git diff --check
```

미실행은 성공으로 기록하지 않는다.

## Completion criteria

- [x] 2단계 적용 전, D-7 §10 확인 1~5, 8(1단계 HTTPS) 결과를 [#424](https://github.com/dnd-side-project/dnd-15th-2-backend/issues/424#issuecomment-7957874013)에 기록했다(성공 여부와 날짜만, CAA 예외 포함).
- [x] 테스트 계획을 사람이 승인했다.
- [ ] 위 정적 검증과 `./harness pr-ready --project-tests`가 통과했고, 독립 검증자가 PASS를 냈다.
- [ ] 승인된 Plan이 삭제 1(8080 규칙), 그 밖 0이다. EC2·EIP·데이터 EBS·SG 본체의 변경·교체가 없다.
- [ ] 작성자가 아닌 @Byuntil이 PR 최종 커밋을 승인했고 보호 workflow로 적용했다.
- [ ] 적용·배포 뒤 D-7 §10 확인 6, 7과 HTTPS 로그인 쿠키 `Secure` 속성을 확인했다.
- [ ] 2026-12-31 전에 위 조건을 모두 충족했다.
