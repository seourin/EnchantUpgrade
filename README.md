# EnchantUpgrade (Paper 26.1.2)

인첸트 북(인첸트 테이블 랜덤 인첸트) + 강화석(모루 10강 강화) 플러그인.

## 빌드
- JDK 25, Maven 3.x 필요
- `mvn clean package` → `target/EnchantUpgrade-1.0.0.jar` 를 서버 `plugins/` 폴더에 넣기

## 명령어 (관리자 전용, 권한 enchantupgrade.admin)
- `/인첸트 [수량]` : 인첸트 북 지급 (책 모양)
- `/강화 [수량]` : 강화석 지급 (메아리 조각 모양)

## 사용법
- 인첸트: 인첸트 테이블을 열고 아이템 칸에 장비를 올린 뒤, 인첸트 북을 들고 그 장비를 클릭 (기존 인첸트는 사라지고 1~7개 랜덤 부여, 개수는 config에서 변경)
- 강화: 모루 왼쪽에 장비, 오른쪽에 강화석을 넣고 결과 아이템을 클릭 (성공/실패/하락/파괴는 config.yml 확률). 강화 후 아이템은 모루 왼쪽 칸에 그대로 남아 연속 강화 가능

설정은 `plugins/EnchantUpgrade/config.yml` 에서 수정할 수 있습니다.
