# D-7 TEST-PLAN-GH-424-CLOSE-PLAINTEXT-8080-TF-001: 8080 규칙을 지운 뒤에도 443 인바운드가 그대로인지 확인한다.
# AWS 접근 없이 mock provider로 실행한다. 아래 값은 형식만 맞춘 placeholder이며 실제 리소스가 아니다.

# aws_iam_policy_document의 mock 기본값은 무작위 문자열이라 aws_iam_role이 JSON 검증에서 거부한다.
mock_provider "aws" {
  mock_data "aws_iam_policy_document" {
    defaults = {
      json = "{}"
    }
  }
}

variables {
  project_prefix                                   = "example"
  name                                             = "server"
  vpc_id                                           = "vpc-00000000"
  subnet_id                                        = "subnet-00000000"
  ecr_repository_arn                               = "arn:aws:ecr:ap-northeast-2:123456789012:repository/example-server"
  ssm_parameter_arns                               = ["arn:aws:ssm:ap-northeast-2:123456789012:parameter/example/server/value"]
  ssm_kms_key_arn                                  = "arn:aws:kms:ap-northeast-2:123456789012:key/00000000-0000-0000-0000-000000000000"
  image_bucket_arn                                 = "arn:aws:s3:::example-media"
  image_bucket_kms_key_arn                         = "arn:aws:kms:ap-northeast-2:123456789012:key/00000000-0000-0000-0000-000000000001"
  ecr_registry                                     = "123456789012.dkr.ecr.ap-northeast-2.amazonaws.com"
  ecr_repository_name                              = "example-server"
  db_password_parameter_name                       = "/example/server/db-password"
  auth_token_secret_parameter_name                 = "/example/server/auth-token-secret"
  push_token_current_key_id_parameter_name         = "/example/server/push-key-id"
  push_token_current_encryption_key_parameter_name = "/example/server/push-key"
  push_token_fingerprint_key_parameter_name        = "/example/server/push-fingerprint"
  push_fcm_project_id_parameter_name               = "/example/server/fcm-project"
  push_fcm_credential_json_parameter_name          = "/example/server/fcm-credential"
  coordinate_current_key_id_parameter_name         = "/example/server/coordinate-key-id"
  coordinate_current_key_parameter_name            = "/example/server/coordinate-key"
  operator_otp_current_key_id_parameter_name       = "/example/server/operator-otp-key-id"
  operator_otp_current_key_parameter_name          = "/example/server/operator-otp-key"
  operator_seed_login_id_parameter_name            = "/example/server/operator-seed-login-id"
  operator_seed_password_parameter_name            = "/example/server/operator-seed-password"
  operator_seed_totp_secret_parameter_name         = "/example/server/operator-seed-totp-secret"
  tls_domain_parameter_name                        = "/example/server/tls-domain"
  media_bucket_name                                = "example-media"
}

run "https_ingress_stays_public_on_443" {
  command = plan

  assert {
    condition = (
      aws_vpc_security_group_ingress_rule.https.ip_protocol == "tcp"
      && aws_vpc_security_group_ingress_rule.https.from_port == 443
      && aws_vpc_security_group_ingress_rule.https.to_port == 443
    )
    error_message = "HTTPS 인바운드 규칙은 443/tcp 하나여야 한다."
  }

  assert {
    condition     = aws_vpc_security_group_ingress_rule.https.cidr_ipv4 == "0.0.0.0/0"
    error_message = "443을 좁히면 TLS-ALPN-01 발급과 갱신이 실패한다(D-7 §2)."
  }
}
