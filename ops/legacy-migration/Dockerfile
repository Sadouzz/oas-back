FROM postgres:18-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends python3 python3-venv ca-certificates openssl \
    && rm -rf /var/lib/apt/lists/* \
    && python3 -m venv /opt/migration \
    && /opt/migration/bin/pip install --no-cache-dir 'psycopg[binary]==3.3.9' 'bcrypt==5.0.0'
WORKDIR /migration
COPY migrate_legacy_mysql_dump.py run.py facturation_oasdb.sql.enc supplier-fk.sql ./
ENTRYPOINT ["/opt/migration/bin/python", "/migration/run.py"]
