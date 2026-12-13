# syntax=docker/dockerfile:1
# ---------------------------------------------------------------------------
# rabbitmqadmin v2: a CLI oficial da API HTTP de gerenciamento (binário Rust, projeto rabbitmqadmin-ng).
# Não confundir com a v1 (script Python baixado do plugin de management, obsoleta): a sintaxe é outra.
#   docker exec -it rabbitmq-lab-rabbitmq-cli rabbitmqadmin list queues
# O arquivo /root/.rabbitmqadmin.conf (abaixo) já aponta para rabbitmq-1:15672, vhost "lab", usuário lab_admin.
# ---------------------------------------------------------------------------
FROM alpine:3.25.0

# Versão e checksums FIXOS (sha256 publicados junto da release no GitHub)
ARG RABBITMQADMIN_VERSAO=2.35.0
ARG SHA256_AARCH64=55213d9bba82c669b205670c2d54e504711f9ca7205bdda50fbc795c45062c4b
ARG SHA256_X86_64=b68f01871ca46d64740693dcfe64e90f409de24cc7583f84ebf84e58f0bb23fa
# Preenchido pelo BuildKit: arm64 (Mac Apple Silicon) ou amd64
ARG TARGETARCH

RUN set -eu; \
    case "${TARGETARCH:-$(uname -m)}" in \
      arm64|aarch64) arq=aarch64; sha="${SHA256_AARCH64}" ;; \
      amd64|x86_64)  arq=x86_64;  sha="${SHA256_X86_64}" ;; \
      *) echo "arquitetura não suportada: ${TARGETARCH}" >&2; exit 1 ;; \
    esac; \
    arquivo="rabbitmqadmin-${RABBITMQADMIN_VERSAO}-${arq}-unknown-linux-musl.tar.gz"; \
    wget -q -O "/tmp/${arquivo}" "https://github.com/rabbitmq/rabbitmqadmin-ng/releases/download/v${RABBITMQADMIN_VERSAO}/${arquivo}"; \
    echo "${sha}  /tmp/${arquivo}" | sha256sum -c -; \
    tar -xzf "/tmp/${arquivo}" -C /tmp; \
    install -m 0755 "$(find /tmp -type f -name 'rabbitmqadmin*' ! -name '*.tar.gz' | head -1)" /usr/local/bin/rabbitmqadmin; \
    rm -rf /tmp/rabbitmqadmin*; \
    rabbitmqadmin --version

# Configuração da CLI: nó "default" = nó 1 do cluster pela rede interna do compose
COPY rabbitmqadmin.conf /root/.rabbitmqadmin.conf

# Fica ligado só para receber "docker exec"
CMD ["sleep", "infinity"]
