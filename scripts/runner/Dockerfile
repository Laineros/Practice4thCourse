FROM docker:28.2.2-cli AS cli
FROM ghcr.io/actions/actions-runner@sha256:c42d2486c3e48af611257202bf1616cceaa916d5b56d5a1c84a5a138d206e84f
COPY --from=cli /usr/local/libexec/docker/cli-plugins/docker-compose /usr/local/libexec/docker/cli-plugins/docker-compose
RUN mkdir -p /home/runner/_work/Practice4thCourse/.support-training
