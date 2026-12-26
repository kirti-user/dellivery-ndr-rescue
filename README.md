# NDR Rescue

Needs Java 21, Maven and Docker.

    docker compose up -d
    mvn test
    mvn spring-boot:run
    ./scripts/verify-step1.sh    # in a second terminal

Environment variables are listed in `.env.example` (export them in your shell; the file is not loaded automatically).
