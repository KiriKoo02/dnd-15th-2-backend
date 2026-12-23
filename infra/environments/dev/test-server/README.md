# Dev Test Server

프론트엔드가 실제 백엔드에 붙어 테스트할 dev 서버 한 대를 만든다.
Infrastructure Design Report `docs/reports/infrastructure/gh-229-D-3.md`
(DESIGN-ID `D-3`, GitHub Issue #229 설계, #233 구현)를 따른다.
Push secret 주입은 승인된 `docs/reports/infrastructure/gh-364-D-5.md`(D-5, #364)를 따른다.
좌표 key 주입은 승인된 `docs/reports/infrastructure/gh-390-D-6.md`(D-6, #390)를 따른다.
HTTPS(TLS 종단)는 승인된 `docs/reports/infrastructure/gh-394-D-7.md`(D-7, #394)를 따른다.

## 리소스

| 리소스 | 설명 |
| --- | --- |
| VPC + 퍼블릭 서브넷 1개 | 단일 AZ. NAT Gateway 없음(예산 제약) |
| EC2 `t3.small`(x86_64) | IMDSv2 필수, Docker Compose로 백엔드+PostGIS 컨테이너 구동 |
| Elastic IP | 프론트엔드가 접근하는 고정 공인 IP |
| 데이터 EBS 볼륨(gp3, 10 GiB) | PostGIS 데이터 전용. 인스턴스와 분리, `prevent_destroy` |
| ECR 리포지토리 | 백엔드 이미지. 최근 `ecr_max_image_count`개만 보존 |
| SSM SecureString 파라미터 15개 | 기존 DB·access token 2개, D-5 push 설정 5개, D-6 좌표 current 설정 2개, D-9 운영자 OTP key 2개·시드 비밀 3개, D-7 TLS 호스트명 1개. `value_wo`로 값을 전달한다 |
| EventBridge Scheduler | 매일 새벽 3시 EC2 자동 정지(H-1). 자동 시작은 없다 |
| SSM 문서 + State Manager association | D-8 서버 백신. ClamAV 1.4를 설치·구성하고 매일 06:00 KST(State Manager cron을 UTC로 해석한다는 가정, apply 후 첫 정기 실행 시각으로 확인)에 다시 적용·판정한다. 모듈의 `enable_antivirus`(기본 true) |

## 예산

월 약 9.55 USD(평일 업무 시간 160시간 구동 가정). 예산 상한 10 USD 대비
여유 4.5%. 인스턴스를 끄지 않고 방치하면 초과한다(설계 보고서 §6, §8).
이 수치는 D-3의 과거 스케줄 구동 가정이다. 상시 구동 이후의 전체 서버 예산 재확인은
D-5 범위 밖 후속 항목이며, 이번 변경으로 예산 준수를 확인한 것은 아니다.

## 적용 절차

### 1. 사전 준비

`infra/environments/dev/storage`(#63)가 먼저 적용되어 있어야 한다. 그
스택의 `post_image_kms_key_arn` output 값을 이 스택의
`media_bucket_kms_key_arn` 변수에 넣는다.

### 2. terraform.tfvars 작성

```bash
cp terraform.tfvars.example terraform.tfvars
# media_bucket_kms_key_arn만 채운다. db_password/auth_token_secret은
# 이 파일에 적지 않는다.
```

### 3. 비밀값 준비

Terraform은 DB 비밀번호와 `QELLO_AUTH_ACCESS_TOKEN_SECRET` 값을 생성하지
않는다(D-3 §5 S-5). 필요한 실행에 별도로 제공한다. D-12 A 교체에는 아래의
보호된 Environment 절차를 따른다.

```bash
export TF_VAR_db_password="<DB 비밀번호>"
export TF_VAR_auth_token_secret="<QELLO_AUTH_ACCESS_TOKEN_SECRET 값>"
```

### 4. init과 plan

```bash
terraform init \
  -backend-config="bucket=<bootstrap state_bucket_name output>" \
  -backend-config="region=ap-northeast-2"
terraform plan -lock-timeout=5m -out=tfplan
```

`apply`는 이 저장소의 정책상 보호된 `infrastructure-apply` GitHub
Environment workflow에서만 실행한다(AGENTS.md 4.8). 로컬이나 Claude Code
세션에서 apply하지 않는다.

## Push secret 준비와 입력

Secret owner·장애 담당은 `@Byuntil`, 백업 담당은 `@tkv00`다. dev 전용 Firebase 프로젝트와
발송 전용 서비스 계정만 사용하며 prod 프로젝트·기본 관리자 계정 credential을 넣지 않는다.
key 발급과 AES/HMAC 난수 생성·입력은 사람이 수행한다. secret 원문, 실제 프로젝트·계정 ID,
ARN과 `.env` 값은 저장소·Issue·로그·CLI 인자에 기록하지 않는다.

| Terraform 입력 | 보호된 workflow secret | 의미 |
| --- | --- | --- |
| `push_token_current_key_id` | `TF_VAR_PUSH_TOKEN_CURRENT_KEY_ID` | 현재 암호화 key ID |
| `push_token_current_encryption_key_base64` | `TF_VAR_PUSH_TOKEN_CURRENT_ENCRYPTION_KEY_BASE64` | standard Base64의 32-byte AES key |
| `push_token_fingerprint_key_base64` | `TF_VAR_PUSH_TOKEN_FINGERPRINT_KEY_BASE64` | AES와 독립적인 standard Base64의 32-byte HMAC key |
| `push_fcm_project_id` | `TF_VAR_PUSH_FCM_PROJECT_ID` | dev Firebase 프로젝트 식별자 |
| `push_fcm_credential_json` | `TF_VAR_PUSH_FCM_CREDENTIAL_JSON` | dev 발송 서비스 계정 JSON |

위 다섯 입력은 `sensitive`와 `ephemeral`이며 `value_wo`에만 전달한다. secret을 담은
Terraform data source나 output을 추가하지 않는다. saved plan의 write-only 입력은 apply 때도
동일한 보호된 입력 경로로 제공해야 한다. D-12 A부터 앱 서명 키도 `sensitive`/`ephemeral`이다.
값은 `infrastructure-apply`의 보호된 secret 입력으로 등록하며 SSM을 콘솔·CLI로 선생성하지 않는다.
다른 GitHub gate, Environment, dispatch 확인 문구와 트리거는 변경하지 않는다.

아래는 D-5 초기 도입 기준이다. **D-12 A는 등록할 원본으로 판단하며 Advanced 전환은 승인되지 않았다.**
D-5에서는 발급 후 compact UTF-8 JSON의 바이트 수만 기록했다. 기본은 Standard(4 KiB 이하)이며,
4 KiB 초과~8 KiB 이하일 때 credential 하나만 Advanced 비용이 승인되었다.
`push_fcm_credential_json_tier` 설정은 사람의 plan과 보호 workflow가 같은 값으로 실행되도록
검토된 Terraform 설정에 반영한 뒤 진행한다. ephemeral JSON에서 tier를 자동 계산하지 않는다.
8 KiB도 넘으면 저장 방식을 재설계할 때까지 중단한다.

새 값에는 각각 대응하는 `_version` 입력이 있다. 새 값 갱신 시 해당 version을 증가시키며
검토된 설정과 사람의 plan 증거에 반영한다. workflow에는 다섯 secret binding만 추가되어
version이나 tier가 secret 등록만으로 자동 변경되지는 않는다.
key ID·AES·HMAC을 배포마다 재생성하지 않는다. 암호화·fingerprint key 회전은 기존 기기
데이터의 복호화·매칭을 손상할 수 있어 별도 계획이 필요하다. 회전 재검토일은 `2027-05-20`이다.

## Push 적용 순서와 권한

1. 사람이 기존 MFA 인프라 역할로 정상 refresh를 사용하는 plan을 실행하고 plan SHA-256,
   normalized resource_changes SHA-256, 리소스 수를 구분해 검토 증거를 만든다.
   현재 plan 역할의 권한은 늘리지 않으며 `-refresh=false` 우회는 금지한다.
2. 인프라 PR·Environment 게이트를 통과한 보호 workflow에서 사람이 apply한다.
   AI 세션은 plan·apply·State/import/taint/force-unlock과 AWS 리소스 변경을 실행하지 않는다.
3. 기존 호스트는 user_data 변경만으로 갱신되지 않으므로 승인된 애플리케이션 배포의 SSM
   명령으로 `.env`와 `compose.push.yaml`을 staging·검증·게시한다. 인스턴스를 교체하거나
   user_data 전체를 재실행하지 않는다.
4. 새 다섯 설정의 존재·형식·JSON 파싱, app health, 기존 DB·access token과 데이터 볼륨 보존,
   SSM Agent Run Command 배포 경로, 허용 목록(현재 15개) 밖 read/decrypt 거부 및 기존 S3 key 접근을
   승인된 환경에서 검증한다. 값·실제 식별자·전체 Compose config를 로그에 출력하지 않는다.
5. #364의 apply와 기존 인스턴스 다섯 설정 주입 검증이 끝난 뒤에만 #365를 main에 병합한다.
   provider와 worker 활성화는 #366의 별도 범위다.

`AmazonSSMManagedInstanceCore`는 유지한다. 그 정책의 광역 파라미터 read를 좁은 Allow만으로
제한할 수 없어 runtime role에 허용 15개 밖 `GetParameter`·`GetParameters`의 명시적 Deny를
둔다. 복호화 Deny는 SSM 기본 key와 그 15개 encryption context에만 적용하며 S3 key는
건드리지 않는다. 실제 IAM·Run Command 동작은 정적 validate만으로 증명되지 않는다.

부팅 정의는 EC2 user data의 16 KiB 제한 때문에 `base64gzip`으로 압축해
`user_data_base64`로 전달한다. secret 값은 포함하지 않는다.
`user_data_replace_on_change = false`와 기존 AMI 무시 정책을 유지하며,
`lifecycle.ignore_changes`에 `user_data`와 `user_data_base64`를 추가한다.
최초 부팅에만 실행되는 user data의 gzip 전환 때문에 기존 인스턴스를 stop/start하지 않기
위한 예외다. 기존 호스트 설정은 D-5 H-2의 deploy workflow가 갱신한다.
추가 승인 증거는 https://github.com/dnd-side-project/dnd-15th-2-backend/issues/364#issuecomment-7037762767 이다.
이 예외로 기존 인스턴스의 부팅 정의 변경은 Terraform에서 반영되지 않으므로,
인스턴스 교체를 다루는 별도 Issue에서 예외 제거를 재검토한다. 실제 변경 효과는 사람의 plan으로 확인한다.

애플리케이션 배포에는 기존 설정에 더해 GitHub variable
`TEST_SERVER_SSM_PARAMETER_PATH_PREFIX`가 필요하다. 기존 root의 파라미터 경로 prefix를
`ssm_parameter_path_prefix` output으로 secret owner가 확인해 설정하며, 실제 값은 문서나 로그에 복사하지 않는다.
runner는 파라미터 이름만 SSM 명령에 넣고 값은 EC2 identity로 호스트 안에서 조회한다.

배포 fixture 테스트는 `docs/test-plans/gh-364-TEST-PLAN-GH-364-PUSH-SECRET-DEPLOY.md`에
추가 승인을 받아 가짜 fixture로만 작성·실행한다. 실제 AWS/GCP 호출과 live 검증은 제외한다.

## Push 배포 실패와 롤백

기존 호스트의 배포는 `.env`와 `compose.push.yaml`을 동일한 staging 작업에서 준비한다.
입력과 effective Compose config의 5개 값·이미지·기존 DB 설정을 메모리에서 비교한 후
파일별 rename으로 게시한다. shell의 `APP_IMAGE`를 상속하지 않으며 app만 재생성한다.
실패 메시지는 단계와 고정 코드만 반환하고 AWS·JSON·Compose 오류 원문은 출력하지 않는다.

호스트의 `/opt/qello/.runtime/previous.json`은 이전 `.env`와 override의 일치하는 한 세트를
담은 root-only 파일이다. override가 없었던 경우도 함께 기록한다.
H-4a에 따라 다음 성공 배포에서만 교체하고 날짜별 사본이나 기간별 보존은 만들지 않는다.
동일 구성 재실행은 기존 백업을 그대로 유지한다.
실패한 배포는 기존 성공 백업을 덮어쓰지 않는다.
파일 게시 중 강제 중단의 복구 정보는 별도 `pending.json`에 남으며 정상 배포는 이 상태를
조용히 무시하지 않는다. 이 파일도 secret이므로 출력하거나 일반 로그에 복사하지 않는다.

게시 이후 app 시작·health가 실패하면 workflow는 실패하고 active env/override를
이전 조합으로 복구한다. 이전 app 컨테이너의 재기동까지 자동으로 성공했다고 보장하지 않는다.
운영자는 기존 배포 workflow의 `image_sha`에 복구할 성공 이미지의 SHA를 지정해 수동 재배포한다.
이 경로는 현재 복구 구성 또는 보관된 직전 성공 세트와 SHA가 일치해야 하며, 최신 SSM을
재조회해 복구본을 덮어쓰지 않는다. 해당 세트가 없는 임의의 과거 이미지로 롤백하면 실패한다.
중단된 게시의 pending 복구본이 있으면 이를 우선하고, 없으면 보관된 이전 성공 세트를 먼저
확인하므로 같은 이미지 SHA에서 secret만 바꾼 배포도 이전 구성으로 복구할 수 있다.
단, D-12 A의 서명 키·FCM 교체가 앱 health와 보관 세트 정리까지 끝난 뒤에는 아래의 복구 경계를 따른다.
health와 설정 존재/형식을 확인한 뒤 복구 완료로 판단한다. 실제 배포·복구는 사람이 수행한다.

## 좌표 current key 준비와 적용

current ID/key만 추가하고 previous 슬롯과 첫 회전은 별도 설계 전까지 사용하지 않는다.
발급·장애·병합 동결 담당은 `@Byuntil`, 복구본 담당은 `@tkv00`이며 회전 재검토일은
`2027-05-25`다. 사람이 독립적인 32-byte AES key를 생성하고 canonical standard Base64로
보호 저장한다. push AES/HMAC과 같은 key는 runtime에서 거부한다.
ID는 비공백·NUL 없는 문자열이고 UTF-8 255 bytes 이하여야 한다.

| Terraform 입력 | infrastructure-apply Environment secret | app 환경변수 |
| --- | --- | --- |
| `coordinate_current_key_id` | `TF_VAR_COORDINATE_CURRENT_KEY_ID` | `QELLO_COORDINATE_CURRENT_KEY_ID` |
| `coordinate_current_key_base64` | `TF_VAR_COORDINATE_CURRENT_KEY_BASE64` | `QELLO_COORDINATE_CURRENT_KEY_BASE64` |

새 두 secret은 repository/organization 수준에 등록하지 않는다. 사람이 scope·접근자·보호
규칙을 확인한 뒤 보호 Environment에만 등록한다. 값 변수는 sensitive/ephemeral이며
`value_wo`로만 전달한다. 이름 output을 공개 로그에 복사하거나 값 data source를 만들지 않는다.
SSM은 Terraform이 생성하므로 수동 선생성하지 않는다.

두 `_version` 변수는 current-only 기간 `1`만 허용하고, 두 리소스에는 `prevent_destroy`를 둔다.
이는 관리자 변경이나 리소스 블록 제거까지 막는 보호가 아니다. owner는 입력을 동결하고
사람 plan에서 삭제·교체·EC2 변경 0을 확인한다. 실제 key를 로컬 plan의 shell/tfvars/인자에
넣지 않으며 새 입력에는 형식에 맞는 공개 합성 fixture만 사용한다.
normalized plan hash는 write-only 실제 key 동일성의 증거가 아니다.

1. 사람이 실제 MFA·secret scope·IAM을 확인하고 원본과 복구본을 대조한다.
2. 인프라 PR 병합 직전 기존 배포가 끝났는지 확인한다. `@Byuntil`은 apply·주입 검증까지
   자동 deploy trigger 경로의 main 병합과 임의 dispatch를 동결한다. 유지할 수 없으면 병합을 보류한다.
3. 승인된 PR과 보호 Environment 게이트를 통과한 workflow에서 사람이 apply한다.
4. `image_sha`를 비운 정상 `workflow_dispatch`로 기존 앱에 먼저 주입한다.
   image_sha를 지정하면 보관 세트를 쓰는 rollback 모드여서 새 SSM 값을 읽지 않는다.
   문서/infra-only 병합은 자동 배포 trigger가 아니므로 명시적 정상 dispatch가 필요하다.
5. `@Byuntil`이 실제 SSM과 실행 중 컨테이너의 두 값을 원본·복구본과 fingerprint로 대조하고
   app health, DB/auth/push 보존과 범위 밖 read/decrypt 거부를 확인한다.
   실제 값·ID·전체 config/inspect·오류 원문을 출력하지 않는다.
6. 네 대상이 MATCH이고 #389 자체 gate도 충족한 뒤에만 #389를 병합하고 동결을 해제한다.

대조 규칙과 사람 로컬 MFA/Run Command 접근은 D-6 §7을 따른다.
UTF-8 ID와 strict decode한 key 각각에 byte 길이의 uint32 big-endian을 앞에 붙여 결합한
bytes의 SHA-256을 사용한다. 원본/복구본/SSM은 사람 로컬 메모리에서 비교하며,
컨테이너는 기대 fingerprint만 받은 Run Command가 MATCH/MISMATCH만 반환한다.
실제 key는 에이전트나 대조용 CI runner로 전달하지 않는다. 기대 fingerprint도 공개 로그·문서에
남기지 않고 명령 이력 접근을 제한한다. 비교 불능은 실패이며 #389 병합을 차단한다.

좌표도 기존 공용 runtime의 `.env`/`compose.push.yaml` staging·게시·previous/pending 복구를
사용한다. 실패 시 위 수동 rollback 경로로 요청 이미지와 맞는 세트만 복구한다.
#389 migration 이후에는 pre-#389 이미지로만 되돌리거나 좌표 key를 제거하지 않는다.
암호문과 백업이 요구하는 key는 보존하고, DB rollback은 #388 담당과 별도 승인한다.
첫 회전은 previous 인프라·reader-first 배포·기술적 배포/부팅 동결을 별도 승인받은 뒤에만 한다.

## 운영자 OTP key와 시드 활성화(D-9 2단계, D-11)

`docs/reports/infrastructure/gh-400-D-9.md`(D-9, #400)에 따라 운영자 TOTP secret 암호화 key 2개와 시드 비밀 3개를
같은 SSM SecureString + `value_wo` 경로로 주입한다. 1단계는 시드를 꺼 둔 채 주입만 했다.
`docs/reports/infrastructure/gh-428-D-11.md`(D-11, #428)는 초기 비밀번호와 TOTP secret을 재발급하고 배포 runtime
상수 `QELLO_AUTH_OPERATOR_SEED_ENABLED`를 `true`로 바꾼다. 개정 1은 운영자와 OTP 암호문이 없을 때만 OTP 암호화
key ID·key를 함께 바꾼다. 이번에만 previous 슬롯 없이 current를 교체하며, 다음 회전은 D-9 H-1의 별도 설계를 따른다.
회전 재검토일은 `2027-06-04`다.
발급·병합 동결·TOTP 등록 운영자·후속 이슈와 두 복구본(TOTP secret, OTP 암호화 key)의 보관은 모두 `@Byuntil`이 맡는다.
복구본은 보호된 비밀번호 관리자에 보관하고 공유하지 않는다. DB 재등록도 `@Byuntil`이 맡되 실행할 때마다 별도 승인을 받는다.

| Terraform 입력 | infrastructure-apply Environment secret | app 환경변수 | 삭제 보호 |
| --- | --- | --- | --- |
| `operator_otp_current_key_id` | `TF_VAR_OPERATOR_OTP_CURRENT_KEY_ID` | `QELLO_OPERATOR_OTP_CURRENT_KEY_ID` | `prevent_destroy` |
| `operator_otp_current_key_base64` | `TF_VAR_OPERATOR_OTP_CURRENT_KEY_BASE64` | `QELLO_OPERATOR_OTP_CURRENT_KEY_BASE64` | `prevent_destroy` |
| `operator_seed_login_id` | `TF_VAR_OPERATOR_SEED_LOGIN_ID` | `QELLO_AUTH_OPERATOR_SEED_LOGIN_ID` | 없음 |
| `operator_seed_password` | `TF_VAR_OPERATOR_SEED_PASSWORD` | `QELLO_AUTH_OPERATOR_SEED_PASSWORD` | 없음 |
| `operator_seed_totp_secret` | `TF_VAR_OPERATOR_SEED_TOTP_SECRET` | `QELLO_AUTH_OPERATOR_SEED_TOTP_SECRET` | 없음 |

위 다섯 secret은 repository/organization 수준에 등록하지 않고 `infrastructure-apply` Environment secret에만 등록한다.
값 변수는 sensitive/ephemeral이며 `value_wo`로만 전달한다. SSM 파라미터는 Terraform이 만들므로 수동 선생성하지 않는다.
시드 초기 비밀번호·TOTP secret과 OTP 암호화 key ID·key의 `_version`은 D-11 개정 1에서 각각 2로 고정한다.
login ID를 포함한 나머지 입력과 version은 그대로다.
다음 교체도 보호 입력의 교체와 승인된 코드의 version 상향을 같은 작업 창에서 진행한다.

준비할 값의 형식은 배포 runtime이 staging 전에 검사하고, 어긋나면 기존 `.env`·`compose.push.yaml`·실행 중 app을
보존한 채 배포를 멈춘다. 원문은 출력하지 않는다.

- OTP key ID: 비공백, NUL 없음, UTF-8 255 bytes 이하. 좌표·push key ID와 겹치지 않는 값으로 정한다.
- OTP key: 신뢰한 로컬 CSPRNG로 만든 32 bytes를 canonical standard Base64 한 줄로 만든다. push AES/HMAC key, 좌표 key와 같으면 거부한다.
- 시드 login ID: 앞뒤 공백 없음, 소문자, 50자 이하.
- 시드 초기 비밀번호: #376 규칙(출력 가능 ASCII, 72자 이하, login ID와 대소문자 무시 동일 금지, 영문 대문자·소문자·숫자·특수문자 중
  2종이면 10자 이상, 3종 이상이면 8자 이상). 첫 로그인 뒤 변경이 강제된다.
- 시드 TOTP secret: 20 bytes 이상 CSPRNG 값을 RFC 4648 Base32로 만든다. 같은 값을 운영자가 인증 앱에 직접 입력하며
  QR 이미지·메신저·에이전트에 보내지 않는다.

닉네임·지역 코드·locale·timezone은 비밀이 아니므로 SSM에 두지 않고 runtime 상수로 둔다. 바꾸려면 코드 리뷰를 거친다.

### 활성화 순서(사람 전용)

1. `@Byuntil`이 시드를 끈 상태의 #427 정상 배포와 안전하게 복구할 이미지·구성 세트를 확인한다. #397 배포, HTTPS(#394),
   평문 운영자 경로 차단(#424), 지정 login ID의 기존 credential 부재도 확인한다. 병합 전 진행·대기 중인 배포가
   없는 것을 확인하고 자동 배포를 유발하는 main 병합, 임의 dispatch, 병렬 인프라 적용과 새 부팅을 동결한다. 동결할 수 없으면 병합하지 않는다.
2. 새 OTP 암호화 key ID·key의 원본과 복구본을 서로 다른 보호 저장소에 보관하고 D-6 §7 방식으로 대조한다.
   MATCH 여부만 남기고 불일치하거나 비교할 수 없으면 중단한다. 이 두 값과 재발급한 초기 비밀번호·TOTP secret을
   기존 보호 Environment 입력에 준비한다. login ID는 바꾸지 않는다.
3. 사람의 plan에서 시드 비밀번호·TOTP secret, OTP 암호화 key ID·key의 SecureString 네 개만 제자리 갱신되는지 확인한다. 생성·교체·삭제나
   다른 diff가 하나라도 있으면 중단한다. `@Byuntil`·`@tkv00`에게 리뷰를 요청하고, 둘 중 PR 작성자가 아닌 최소 한 명의
   최종 head 승인과 Ruleset을 확인한다. 병합 commit·검토된 plan 해시·State 최신성 일치, 별도의 `infrastructure-apply`
   Environment 승인과 확인 문구를 거친 보호 workflow만 적용한다.
4. 적용 직전 사람이 `operator_credential` 전체 행 수와 `otp_secret_ciphertext`가 NULL이 아닌 행 수가 모두 0인지
   확인하고 건수만 기록한다. 하나라도 있거나 확인할 수 없으면 적용을 중단하고 previous 슬롯 설계로 돌아간다.
   `INFRA_APPLY_ENABLED`는 보호된 적용 실행 중에만 `true`로 둔다. 성공·실패·취소와 무관하게 실행 종료 즉시 `false`로
   복원하고 재확인한다. 복원 상태가 불명확하면 중단한다. 이 스위치는 승인 절차를 대체하지 않는다.
5. 적용 성공·수렴 확인 후 `@Byuntil`이 네 새 원본을 각각 SSM 값과 보호된 환경의 메모리에서 비교한다. OTP 암호화 key ID·key는
   복구본까지 포함해 D-6 §7 방식으로 대조한다. MATCH 여부만 기록하고 불일치하거나 비교할 수 없으면 배포하지 않는다.
   값·해시·비교 입력 또는 전체 config/inspect는 남기지 않는다.
6. `main`에서 `image_sha`를 비운 정상 `workflow_dispatch`로 배포한다. 기존 호스트의 적용 자체는 앱을 재기동하지 않는다.
   #390의 최종 설정 비교 방식으로 새 OTP 암호화 key ID·key가 반영됐는지 값 노출 없이 확인한다.
   health와 최초 시드의 `created=true`, `otpEnrolled=true`를 확인하고, `@Byuntil`이 HTTPS에서 초기 비밀번호 → 새 OTP →
   비밀번호 변경 → 로그아웃 → 새 비밀번호와 새 OTP 재로그인을 확인한다. 세션 쿠키는 `Secure` 유무만 확인한다.
7. 인수와 후속 이슈를 기록한 다음 동결을 해제한다. `@Byuntil`은 #428 완료 후 14일 이내로 3단계 기한을 잡는다.
   별도 이슈에서 시드를 비활성화하고, 비밀 입력·SSM 조회/IAM·실행 환경과 보관 세트의 사본 제거 순서를 승인받는다.
   계정·OTP 암호화 key·감사 기록을 보존한다.

게시 전 검증 실패는 기존 실행 앱과 게시 파일을 보존한다. 게시 뒤 파일 복원이나 TLS 실패가 실행 앱·DB 복구를 뜻하지 않는다.
수동 rollback은 검증된 이미지와 일치하는 보관 세트가 있을 때만 가능하다(pending 우선). rollback은 새 SSM 값을 읽지 않으며
이미 생성된 계정·등록·세션을 취소하지 않는다. 운영자가 등록된 뒤에는 OTP 암호문을 읽지 못하게 하는 교체 전 key 세트로
rollback하지 않는다. 새 key가 든 안전한 세트가 없으면 중단하고 새 key로 정상 배포하는 복구 경로를 검토한다.

### TOTP secret 분실·노출 시 재등록(사람 전용)

1. `@Byuntil`이 대상 계정 하나와 등록 운영자의 신원을 확인하고 접근·배포·재기동을 통제한다. 로그인을 포함한 기존 인증·
   OTP 대기 세션을 차단하거나 만료시킬 수 없으면 DB를 바꾸지 않는다. 이 절차는 시드가 켜진 2단계만 해당하며 OTP 암호화
   key 유실·회전에는 적용하지 않는다.
2. 새 TOTP 입력과 다음 버전의 별도 승인을 받아 보호 적용한 뒤 `image_sha` 공란으로 정상 재배포한다. 새 입력·시드 활성 상태를
   실행 세트와 비공개 대조하고 기존 DB 등록이 유지되는지 확인한다. 옛 세트로 부팅하거나 rollback하는 경로를 차단한다.
3. DB 변경 건별 승인과 보호된 백업·복구 가능성을 확인한다. 단일 트랜잭션에서 대상 credential을 잠그고 ID와 등록 상태를
   확인한 뒤 그 행의 `otp_secret_ciphertext`, `otp_last_used_step`만 NULL로 한다. 정확히 1행일 때만 커밋한다.
   상태 불일치나 0행·복수면 취소한다. credential 삭제, 다른 계정·비밀번호 해시·감사 기록 변경은 하지 않는다.
4. 새 설정으로 통제된 재기동 후 `created=false`, `otpEnrolled=true`, 새 OTP 로그인과 다음 기동의 `false/false`를 확인한
   뒤 접근을 복원한다. 실패 시 접근을 차단한 채 새 입력과 대상을 다시 확인한다. DB부터 비우거나 옛 세트·옛 등록을 복원하지 않는다.

롤백은 위 Push 배포 롤백과 같은 경로를 쓴다. #397 병합 뒤에는 OTP key 설정을 제거하지 않는다.
OTP key 파라미터를 삭제하려면 `prevent_destroy` 해제를 별도로 승인받는다.

## 앱 서명 키와 dev FCM 자격 증명 교체 (D-12 A, 사람 전용)

`docs/reports/infrastructure/gh-429-D-12.md`의 A에만 적용한다. DB 비밀번호·좌표·운영자·push token
암호화 설정은 바꾸지 않는다. 두 입력은 `sensitive`/`ephemeral`이며 `value_wo`로만 전달한다.
`auth_token_secret_version`과 `push_fcm_credential_json_version`은 A에서 각각 `2`로 고정한다.
같은 tier를 유지한다. 다음 교체에는 별도의 승인과 쓰기 버전 상향이 필요하다.

1. **OPS-001 · 준비와 보호 적용.** `@Byuntil`이 #427 배포와 #428 적용·배포·인수를 확인한다. A PR은
   Ruleset과 `@Byuntil`·`@tkv00` 중 PR 작성자가 아닌 지정 리뷰어 최소 한 명의 최종 head 승인을 충족해야
   한다. 병합과 적용 사이 다른 병합·apply·배포·rollback·호스트 재시작을 동결한다. 대기 중인 명령이 없고
   현재 이미지·구성이 건강한지 확인한다. 원본과 보호된 복구본을 준비한다. 앱 서명 키는 UTF-8 32바이트
   이상이어야 하며 FCM은 동일 dev 발송 계정의 새 키를 사용한다. 등록할 UTF-8 JSON **원본**의 크기를
   비공개로 확인한다(파일이면 `wc -c`로 내용 없이 바이트 수 확인). **4096바이트 초과는 중단**한다.
   배포 중 compact JSON으로 줄어드는 크기는 승인 근거가 아니다. 새 값 두 개는 각각
   `TF_VAR_AUTH_TOKEN_SECRET`, `TF_VAR_PUSH_FCM_CREDENTIAL_JSON`으로 `infrastructure-apply`
   Environment에 등록한다. repository 수준의 옛 값이 대신 쓰이지 않는지 scope와 갱신을 확인한다.
   사람이 병합 커밋의 plan에서 `aws_ssm_parameter.auth_token_secret`과
   `aws_ssm_parameter.push_fcm_credential_json`만 제자리 갱신되는지 확인한다(갱신 2, 생성·삭제·교체
   및 다른 변경은 0). 차이가 있으면 중단하고 `-target`을 쓰지 않는다. 병합 커밋·검토 plan 해시·State
   최신성·별도 Environment 승인·확인 문구를 확인한 보호 workflow에서만 적용한다.
   `INFRA_APPLY_ENABLED`는 실행 종료 직후 결과와 관계없이 `false`로 복원한다. 수렴과 새 SSM 값의
   일치를 비공개로 확인하기 전 배포하지 않는다.
2. **OPS-002 · 인증.** 같은 테스트 계정·Android 에뮬레이터로 전환 전 보호 API 요청을 확인한다. 수렴 뒤 `main`에서
   `image_sha`를 비운 정상 배포를 한다. 새 앱에서 옛 access token의 보호 요청은 401, 유효한 기기의
   `POST /api/v1/auth/token` 자동 재발급은 200이어야 한다. 새 token 저장, 원 요청 성공, 기존 계정 유지를
   모두 확인한다. 재발급 401은 계정 삭제로 이어지므로 인수 실패다.
3. **OPS-003 · 폐기 전 발송.** 발급 전 dev 테스트 계정과 수신용 에뮬레이터 한 대, 검토 전 질문 제안 두 개를
   준비한다. 푸시·제안 결과 알림 허용, 조용한 시간 밖, 일일 발송 예산 여유를 확인한다. 운영자가 첫 제안에
   `POST /admin/questions/proposals/{proposalId}/review`와 `/reject`를 차례로 호출한다. 승인하면 질문이
   이용자에게 공개되므로 반려만 쓴다. 최대 10분의 묶음 창과 worker 시간을 고려해 새 앱의 FCM 발송 성공과
   에뮬레이터 수신을 둘 다 확인한다. API 200, 알림함 생성이나 콘솔 직접 발송만으로는 통과가 아니다.
4. **OPS-004 · 폐기와 재확인.** OPS-002/003 통과, 현재 앱의 새 입력 사용과 구 `previous.json`·`pending.json`
   부재를 값 출력 없이 확인한다. **새 FCM 키 발급 후 2시간 이내에 옛 키를 비활성화·폐기**하고 두 번째
   제안을 반려해 별개 이벤트를 만들고 발송·수신을 다시 확인한다. 시한 내 검증할 수 없으면 동결을 유지하고 즉시
   담당자에게 발송 중지·구 키 차단 여부를 판단하도록 요청한다. 임의로 연장하지 않는다. 최신 `main`에서
   다른 소비자가 없는지 확인한 뒤 repository 수준의 동명 secret 두 개만 제거한다. 이미 발급된 단기 OAuth
   토큰은 키 삭제와 함께 취소되지 않는다. 결과는 성공 여부·날짜만 남기고 인수 뒤 동결을 해제한다.
5. **OPS-005 · 복구 리허설.** 실서비스 장애 주입 없이 아래 경계를 사전 확인한다.
   - 조회·검증·pull 실패는 게시 전 실패다. 입력·실행 조건을 고쳐 공란 SHA로 배포한다. SSM 결과가
     `UNKNOWN`이면 기존 명령 종료를 확인하기 전 중복 전송하지 않는다.
   - 게시 중단·start·health 실패 또는 회전 정리 실패로 pending이 남으면 공란 배포는 거절된다.
     **구 FCM 키 폐기 전** 담당자가 구 서명 키 재신뢰 위험을 수락하는 경우에만 `main`에서
     **게시 전 이미지 SHA**로 비상 rollback한다. pending 우선이며 SSM을 새로 읽지 않는다.
     파일 복원만으로 성공 처리하지 말고 앱 재생성과 health를 확인한다. pending을 수동으로 옮기지 않는다.
   - 서명 키나 FCM 값이 바뀌면 health 뒤 `previous`를 먼저 지우고 `pending` 삭제까지 끝내야 한다.
     어느 삭제라도 실패하거나 명령이 중단되면 폐기하지 않는다. 두 슬롯이 이미 없으면 현 세트로 전진
     복구한다. TLS 실패는 앱 커밋 이후이므로 TLS를 복구한 뒤 인수를 다시 한다.
   - 정상 전환 직후 같은 SHA라도 현재의 새 구성만 쓰며, 보관 세트 없는 과거 SHA는 거절된다.
     일시 장애는 공란 정상 재배포로, 이미지 결함은 **앱 변경만** 되돌린 수정 PR의 새 이미지와 공란 정상
     배포로 복구한다. 옛 workflow ref, `.env`, 호스트 백업으로 구 세트를 재구성하지 않는다.
     두 값이 모두 그대로인 일반 배포는 종전 rollback 계약을 유지한다.

## HTTPS 적용 (D-7)

호스트의 Caddy 컨테이너가 443에서 TLS 1.2 이상을 종단하고 app 컨테이너로 프록시한다.
인증서는 Let's Encrypt가 TLS-ALPN-01로 발급·갱신하며 ACME 계정 키와 인증서는 데이터 볼륨의
`/data/caddy`(root 전용)에 저장한다. 80은 열지 않는다. 비용 증분은 0 USD다.
적용은 두 단계 PR로 나눴다.

- 1단계(#394): 443 인바운드 규칙, `tls-domain` SSM 파라미터, 인스턴스 Role의 SSM 조회 목록(14개에서 15개),
  배포 runtime의 Caddy와 `application-dev.yml`의 프록시 설정.
- 2단계(#424): 8080 인바운드 규칙과 `SECURITY-EXCEPTION` 삭제, app 게시를 `127.0.0.1:8080` 하나로 제한,
  dev 세션 쿠키 `secure=true`.

2단계 이후 외부에서 닿는 경로는 443뿐이다. 8080은 호스트 안의 배포 health check가 쓴다. TLS가 실패하면
대신할 평문 경로가 없다. 배포 runtime은 TLS override(`compose.tls.yaml`)의 `ports: !override`로 게시를
대체하고, effective 설정의 app 게시가 루프백 하나가 아니면 publish 전에 실패한다. `/opt/qello/compose.yaml`만
지정해 `up`을 실행하면 override가 빠져 전체 주소에 게시되므로 app은 배포 workflow로만 다시 만든다.

### 사전 준비 (사람)

1. 도메인 등록 기관 DNS에 `<dev-api-domain>` A 레코드(Elastic IP)와 CAA 레코드
   `0 issue "letsencrypt.org"`, `0 issuewild ";"`를 둔다. AAAA 레코드는 두지 않는다. AAAA가 있으면
   Let's Encrypt가 IPv6로 검증을 시도해 실패한다. `dig`로 전파를 확인한다.
   현재 DNS 업체는 CAA 타입을 지원하지 않아 test-server는 CAA 없이 진행한다(#424, 2026-12-23 결정). 다른 인증
   기관도 이 이름의 인증서를 발급할 수 있는 위험이 남는다.
2. SSM 세션에서 `docker compose version`이 v2.24.4 이상인지, `docker info`의 daemon `iptables`가 기본값(true)인지
   확인한다(`!override`와 프록시 신뢰 전제).
3. `infrastructure-apply` Environment secret `TF_VAR_TLS_DOMAIN`에 호스트명을 등록한다.
   repository variable은 로그에서 마스킹되지 않으므로 쓰지 않는다. 형식은 소문자 LDH 호스트명이며
   와일드카드와 IP 주소는 `tls_domain` validation과 runtime 검사가 모두 거부한다.

| Terraform 입력 | infrastructure-apply Environment secret | 의미 |
| --- | --- | --- |
| `tls_domain` | `TF_VAR_TLS_DOMAIN` | HTTPS 호스트명. `sensitive`와 `ephemeral`이며 `value_wo`로만 전달 |
| `tls_domain_version` | 없음(기본값 1) | 값을 바꿀 때 증가시키는 `value_wo_version` |

### 적용 순서

1단계(#394, 새 환경에서 처음 적용할 때):

1. 사전 준비 1~3을 끝낸다.
2. 1단계 PR을 병합하고 보호 workflow로 apply한다. 병합 직후 main push 자동 배포는 `tls-domain` 조회가
   publish 전에 실패하고 기존 구성이 유지된다. 예상된 실패다.
3. apply 뒤 배포 workflow를 `image_sha` 없이 수동 dispatch한다. runtime이 app 배포를 커밋한 다음 Caddy를 기동하고
   `https://<dev-api-domain>/actuator/health`가 CA 검증을 통과해야 성공한다.
4. D-7 §10 확인 절차 1~5, 8을 수행하고 클라이언트 base URL을 `https://<dev-api-domain>`으로 전환하도록 공지한다.

2단계(#424):

1. 병합 전에 1단계 §10 확인 1~5, 8이 통과했고 클라이언트가 HTTPS 주소를 쓰는지 확인한다.
2. 2단계 PR을 병합한다. `application-dev.yml`이 바뀌어 main push 자동 배포가 바로 돌고, 이 배포가 app을
   루프백 게시로 바꾼다. 따라서 외부 평문 접속은 apply 전인 이 시점에 끊긴다. 자동 배포가 끝날 때까지 기다린다.
3. 보호 workflow로 apply한다. 예상 Plan은 삭제 1(8080 인바운드 규칙), 생성·변경·교체 0이다. 다르면 중단한다.
4. 배포 workflow를 `image_sha` 없이 수동 dispatch해 게시 범위를 다시 검증한다.
5. D-7 §10 확인 6, 7과 HTTPS 로그인 쿠키의 `Secure` 속성을 확인한다. `SECURITY-EXCEPTION` 만료일
   2026-12-31 전에 끝낸다.

확인 절차의 명령과 판정 기준은 `docs/reports/infrastructure/gh-394-D-7.md` §10에 있다.
결과에는 성공 여부와 날짜만 남기고 실제 도메인·IP는 저장소에 기록하지 않는다.

### 배포 실패와 롤백

- TLS 단계(`runtime tls FAILED`)가 실패해도 app 배포는 이미 커밋되어 `pending.json`이 남지 않는다. app은
  루프백에만 게시되므로 TLS가 복구될 때까지 외부 접속은 되지 않는다. DNS·CAA를
  고치고 `dig`로 전파를 확인한 뒤 일반 배포를 다시 실행한다. Let's Encrypt의 실패 검증 한도(같은 계정·호스트명
  시간당 5회)가 있어 확인 없이 반복 배포하지 않는다. 설정이 같아 Caddy가 재생성되지 않았다면 첫 probe가 실패할 때만
  runtime이 Caddy를 한 번 재기동한다.
- 이미지 rollback(`image_sha` 지정)은 SSM을 조회하지 않고 기존 `tls.env`를 그대로 쓰며 TLS 파일을 템플릿에서 다시
  만든다. rollback 세트(`.env`, `compose.push.yaml`)와 분리되어 있어 Caddy 구성이 TLS 이전으로 되돌아가지 않는다.
  TLS를 적용한 적 없는 호스트의 rollback은 `runtime tls SKIPPED`로 끝난다.
- rollback도 TLS 파일을 현재 runtime에서 다시 만들기 때문에, 1단계 때 만든 `compose.tls.yaml`이 남은
  호스트도 루프백 게시가 된다. 이 보장은 dispatch에 선택한 ref의 runtime을 따른다. 2단계 이전 ref로 dispatch하면
  전체 주소에 게시하므로 `main`에서 실행한다. 2단계 이전 이미지로 rollback하면 세션 쿠키의 `Secure`가 빠진다.
- 평문 복귀는 설정 변경만으로 할 수 없다. 2단계 revert(8080 인바운드 규칙과 루프백 게시)의 보호 apply와 배포,
  그리고 `SECURITY-EXCEPTION` 재승인이 필요하며 2026-12-31 이후에는 예외 연장 승인 없이 불가능하다.
  TLS 장애는 원인 수정과 Caddy 재시작을 우선한다.

### 월간 점검

자동 만료 알림은 없다(비용 상한). 월 1회 SSM 세션 또는 로컬에서 남은 기간이 10일 미만인지 확인한다.

```bash
openssl s_client -connect <dev-api-domain>:443 -servername <dev-api-domain> </dev/null 2>/dev/null \
  | openssl x509 -noout -checkend 864000
```

`Certificate will not expire`가 나와야 한다. Caddy는 남은 수명의 약 1/3에서 갱신하므로 30일 기준은 정상 상태에서도
오탐한다. 인스턴스가 꺼져 있던 기간에 갱신 창이 지났다면 시작 후 `docker compose logs caddy`를 확인하고 필요하면
Caddy를 재시작한다.

## 값 갱신

`db_password`나 `auth_token_secret`을 바꿀 때는 같은 값을 다시 넣어도
`value_wo_version`(`db_password_version`, `auth_token_secret_version`)을
반드시 증가시켜야 Terraform이 갱신을 인식한다(`value_wo` 인자의 요구사항).

## 운영

- 접속은 SSM Session Manager로만 한다. 22번 포트는 열려 있지 않다.

  ```bash
  aws ssm start-session --target <instance_id output 값>
  ```

- 인스턴스가 꺼져 있으면 콘솔 또는 CLI로 수동 시작한다. 자동 시작은
  구현하지 않았다(자동 정지만 H-1 범위).
- 컨테이너 로그는 인스턴스 안에서 `docker compose -f /opt/qello/compose.yaml logs`로 확인한다.
- 데이터 초기화가 필요하면 데이터 볼륨을 재생성한다. Flyway가 빈 DB에
  스키마를 다시 적용한다(V1~V27).

## 서버 백신(D-8)

`docs/reports/infrastructure/gh-393-D-8.md`(D-8, #393)에 따라 모듈이 ClamAV 1.4 구성 SSM 문서와
State Manager association을 만든다. association 대상은 모듈이 이 인스턴스 ID 하나로 고정하며
스택 변수로 바꿀 수 없다. 이 스택은 `enable_antivirus`를 넘기지 않아 기본값(켜짐)을 쓴다.

association 일정 `cron(0 21 * * ? *)`은 06:00 KST이며, State Manager cron을 UTC로 해석한다는 가정(D-8 §1 ASSUMED)에 기댄다.
apply 후 콘솔에서 첫 정기 실행 시각이 06:00 KST인지 확인하고 다르면 표현식을 고친다.

첫 검사는 자동으로 시작하지 않는다. 낮 시간 apply 직후 2 GiB 서버에서 검사가 메모리를 쓰는 것을 피하기 위해서다.
apply 후 `sudo systemctl start qello-clamscan.service`를 한 번 실행하고 **끝난 뒤** 아래 화면을 캡처한다
(검사 시간은 최대 4시간이며 `systemctl is-active qello-clamscan.service`가 `inactive`가 되면 끝난 것이다).
검사 결과가 없으면 `sudo qello-av-status`에 마지막 검사 결과가 나오지 않는다.

apply 후 신고서 증빙은 다음 순서로 캡처한다. 상세 절차와 실패 코드 대응은
`docs/security/antivirus-operations.md`를 따른다.

1. Systems Manager → State Manager → `antivirus_document_name` output과 같은 이름의 association.
   상태 Success, 일정, 최근 실행 이력.
2. Session Manager에서 `sudo qello-av-status`. 엔진·시그니처 버전, 마지막 업데이트 성공, 다음 업데이트·검사 시각, 마지막 검사 결과.
3. `systemctl list-timers 'qello-*'`와 `sudo tail -n 20 /var/log/clamav/freshclam.log`.

캡처에서 계정 ID, 인스턴스 ID, IP와 ARN은 가린다. 문서는 콘솔에서 고치지 않고 PR로만 바꾼다.

## 알려진 제약

- 외부 접속은 443(HTTPS)만 가능하다. 8080 평문 공개 예외(D-3 §5 S-1)는 D-7 2단계(#424)에서 종료했다.
- 이 스택만으로는 애플리케이션이 정상 기동하지 않을 수 있다.
  `application.yml`의 알림(FCM) 관련 설정 등 기본값이 없는 속성이
  남아 있으면 컨테이너가 크래시 루프에 빠진다. dev 프로파일로 이 속성들을
  완화하는 작업은 #230 범위다.
