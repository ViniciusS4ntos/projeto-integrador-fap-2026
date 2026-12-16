#!/bin/sh
set -eu

echo "[FullFast] Configurando servidor de execucao..."

mkdir -p /run/sshd
mkdir -p /home/terabits/.ssh
mkdir -p /etc/ssh/host-keys
mkdir -p /etc/ssh/known-hosts
mkdir -p /opt/terabits/apps

chown terabits:terabits /opt/terabits/apps
chmod 700 /opt/terabits/apps

if [ ! -s /keys/authorized_keys ]; then
    echo "[ERRO] Chave publica SSH nao encontrada."
    exit 1
fi

cp /keys/authorized_keys /home/terabits/.ssh/authorized_keys

chown -R terabits:terabits /home/terabits/.ssh
chmod 700 /home/terabits/.ssh
chmod 600 /home/terabits/.ssh/authorized_keys

if [ ! -f /etc/ssh/host-keys/ssh_host_ed25519_key ]; then
    ssh-keygen -t ed25519 \
        -f /etc/ssh/host-keys/ssh_host_ed25519_key -N ""
fi

chmod 600 /etc/ssh/host-keys/ssh_host_ed25519_key
chmod 644 /etc/ssh/host-keys/ssh_host_ed25519_key.pub

awk '{ print "execution-server " $1 " " $2 }' \
    /etc/ssh/host-keys/ssh_host_ed25519_key.pub \
    > /etc/ssh/known-hosts/known_hosts
chmod 644 /etc/ssh/known-hosts/known_hosts

echo "[FullFast] Validando configuracao SSH..."
/usr/sbin/sshd -t -f /etc/ssh/sshd_config

echo "[FullFast] Iniciando Docker Engine..."
dockerd-entrypoint.sh dockerd \
    --host=unix:///var/run/docker.sock \
    --group=docker &

DOCKER_PID=$!

trap 'kill -TERM "$DOCKER_PID" 2>/dev/null || true' TERM INT

echo "[FullFast] Aguardando Docker Engine..."

ATTEMPTS=0

until docker info >/dev/null 2>&1; do
    ATTEMPTS=$((ATTEMPTS + 1))

    if [ "$ATTEMPTS" -ge 60 ] || ! kill -0 "$DOCKER_PID" 2>/dev/null; then
        echo "[ERRO] Docker Engine indisponivel."
        kill -TERM "$DOCKER_PID" 2>/dev/null || true
        exit 1
    fi

    sleep 2
done

echo "[FullFast] Configurando rede Docker..."

if ! docker network inspect fullfast-net >/dev/null 2>&1; then
    docker network create fullfast-net
    echo "[FullFast] Rede fullfast-net criada."
else
    echo "[FullFast] Rede fullfast-net existente."
fi

echo "[FullFast] Iniciando SSH e SFTP..."
/usr/sbin/sshd -f /etc/ssh/sshd_config

echo "[FullFast] Servidor de execucao operacional."

wait "$DOCKER_PID"
