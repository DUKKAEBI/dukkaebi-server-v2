# judge-worker

독립적인 채점 실행 환경을 위한 빈 스켈레톤입니다.

이 서비스는 나중에 **Go**로 작성할 예정입니다. 지금은 폴더 자리만 만들어 두었고, 채점 엔진이나 워커 코드는 포함하지 않습니다. 실제 채점 구현은 채점 요구사항과 격리 환경이 정해진 뒤로 미룹니다.

로컬 구성은 처음 한 번 `./setup.sh`를 실행하고 `docker compose up -d`로 시작합니다. 자세한 순서는 [루트 README](../README.md)를 따릅니다.

- RabbitMQ AMQP: `localhost:5672` (management: `http://localhost:15672`)
- 제출 상태 관리: 현재 Submission 서비스는 없습니다.
