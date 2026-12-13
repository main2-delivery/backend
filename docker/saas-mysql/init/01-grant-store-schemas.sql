-- [목적] store-server 전용 계정이 매장 스키마(ddip_store_12, ddip_store_34 …)를 만들고 쓸 수 있게 권한 부여
--   compose 의 MYSQL_USER 는 MYSQL_DATABASE(ddip_saas) 하나의 권한만 받음
--   매장 스키마는 가입할 때마다 늘어나므로 이름 대신 패턴으로 한 번만 부여 (앞으로 생길 스키마까지 포함)
--   \_ : 밑줄 글자 그대로 (그냥 _ 는 "아무 글자 1개"), % : 아무 글자 여러 개
--   이 파일은 saas-mysql 컨테이너가 처음 만들어질 때(볼륨이 비어 있을 때) root 로 한 번 실행됨
GRANT ALL PRIVILEGES ON `ddip\_store\_%`.* TO 'ddip_saas'@'%';