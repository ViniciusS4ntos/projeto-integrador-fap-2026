
FROM docker:29.8.0-dind

RUN apk upgrade --no-cache \
    && apk add --no-cache openssh-server openssh-keygen bash \
    && adduser -D -s /bin/bash terabits \
    && (getent group docker || addgroup -S docker) \
    && addgroup terabits docker \
    && passwd -d terabits \
    && mkdir -p /opt/terabits/apps /run/sshd \
    && chown -R terabits:terabits /opt/terabits \
    && chmod 700 /opt/terabits/apps

COPY sshd_config /etc/ssh/sshd_config
COPY entrypoint.sh /usr/local/bin/fullfast-entrypoint.sh

RUN sed -i 's/\r$//' /usr/local/bin/fullfast-entrypoint.sh \
    && chmod +x /usr/local/bin/fullfast-entrypoint.sh

EXPOSE 22 4000-4020

ENTRYPOINT ["/bin/sh", "/usr/local/bin/fullfast-entrypoint.sh"]