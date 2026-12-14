#!/bin/bash
# =====================================================================
# MySQL 컨테이너 첫 실행 때 한 번: 스키마 두 개와 앱별 전용 계정 (docker-compose.yml, NFR-MNT-04)
#   ttak      ← DB_USERNAME / DB_PASSWORD                (backend/.env)
#   mock_bank ← MOCK_BANK_DB_USERNAME / MOCK_BANK_DB_PASSWORD (mock-bank/.env)
# 계정마다 자기 스키마에만 권한을 준다 (정산 서버는 mock_bank를, 모의 은행은 ttak을 못 본다. POL-19)
#
# [mysql 클라이언트를 직접 부르는 이유] MySQL 이미지는 이 파일에 실행 권한이 있으면 "실행", 없으면 "읽어 들이기(source)"를 한다.
# 윈도우에서 연결한 파일은 실행 권한이 있는 것처럼 보일 수 있어서, 이미지의 도우미 함수(docker_process_sql)에 기대지 않는다.
# 초기화 중인 서버에 root(무작위 비밀번호, 이미지가 MYSQL_ROOT_PASSWORD로 넘겨줌)로 소켓 접속한다.
#
# 비밀번호 값은 SQL 문자열에 들어가므로 작은따옴표(')를 쓰지 않는다.
# [줄 끝은 반드시 LF] 윈도우 줄 끝(CRLF)이면 bash가 읽지 못한다. 저장소는 .gitattributes로 LF지만,
#   이 파일은 내 PC 폴더를 그대로 컨테이너에 연결하므로 내 PC 파일 자체가 LF여야 한다 (IntelliJ 오른쪽 아래 CRLF → LF)
# =====================================================================
# -u(빈 변수 오류)는 쓰지 않는다: 이 파일이 source되면 설정이 이미지 시작 스크립트에도 남아, 뒤쪽 코드가 멈출 수 있다
set -eo pipefail

: "${DB_USERNAME:?backend/.env에 DB_USERNAME이 없습니다}"
: "${DB_PASSWORD:?backend/.env에 DB_PASSWORD가 없습니다}"
: "${MOCK_BANK_DB_USERNAME:?mock-bank/.env에 MOCK_BANK_DB_USERNAME이 없습니다}"
: "${MOCK_BANK_DB_PASSWORD:?mock-bank/.env에 MOCK_BANK_DB_PASSWORD가 없습니다}"

echo "[ttak] ttak, mock_bank 스키마와 전용 계정을 만듭니다"

MYSQL_PWD="${MYSQL_ROOT_PASSWORD}" mysql --protocol=socket -uroot <<EOSQL
CREATE DATABASE IF NOT EXISTS ttak CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS mock_bank CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS '${DB_USERNAME}'@'%' IDENTIFIED BY '${DB_PASSWORD}';
GRANT ALL PRIVILEGES ON ttak.* TO '${DB_USERNAME}'@'%';

CREATE USER IF NOT EXISTS '${MOCK_BANK_DB_USERNAME}'@'%' IDENTIFIED BY '${MOCK_BANK_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON mock_bank.* TO '${MOCK_BANK_DB_USERNAME}'@'%';
EOSQL

echo "[ttak] 완료"