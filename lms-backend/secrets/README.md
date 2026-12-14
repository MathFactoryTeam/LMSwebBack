# secrets/

AWS 액세스 키 `.csv`처럼 **커밋하면 안 되는 파일**을 두는 곳입니다.
이 README를 빼고 이 폴더의 모든 파일은 git과 Docker 빌드에서 제외됩니다.

- 예: `secrets/lms-server_accessKeys.csv`
- 서버에는 이 폴더를 올리지 않습니다. 필요한 값만 서버의 `.env`에 옮겨 적습니다.
- 키가 유출됐다고 의심되면 AWS 콘솔(IAM → lms-server → 보안 자격 증명)에서 바로 비활성화하고 새로 만드세요.
