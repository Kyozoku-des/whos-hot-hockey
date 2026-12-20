# The official PostgreSQL image without gosu.
#
# The upstream entrypoint starts as root, fixes data directory ownership and then
# re-executes itself through gosu as the postgres user. gosu is built by upstream with
# an old Go toolchain and carries most of the image's scanner findings. Starting as the
# postgres user skips that path entirely, so the binary is never needed: the data
# directory is already owned by postgres in existing volumes and in fresh named volumes,
# which copy the image's ownership. Same Debian base and PostgreSQL major version as
# before, so existing data directories need no migration.
FROM postgres:17
# Take Debian security fixes released since the base image was built, as the Alpine
# images do with apk upgrade. The PostgreSQL packages are held so the server and client
# stay at the version the base image tag pins; only OS packages are upgraded.
RUN pg_packages=$(dpkg-query -W -f '${Package}\n' | grep -E '^(postgresql|libpq)') \
 && apt-mark hold $pg_packages > /dev/null \
 && apt-get -o APT::Update::Error-Mode=any update \
 && DEBIAN_FRONTEND=noninteractive apt-get upgrade -y --no-install-recommends \
 && apt-mark unhold $pg_packages > /dev/null \
 && rm -rf /var/lib/apt/lists/* \
 && rm /usr/local/bin/gosu
USER postgres
