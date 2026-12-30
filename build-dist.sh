#!/bin/bash
# 构建部署包：mvn 打包 + 收集 jar 和外置配置到 dist/
set -e
cd "$(dirname "$0")"

mvn package -DskipTests -q

rm -rf dist
mkdir -p dist
cp target/ems-corba-gateway-*.jar dist/
cp src/main/resources/application.yml dist/application.yml

cat > dist/start.sh <<'EOF'
#!/bin/bash
# Spring Boot 会自动读取同目录 ./application.yml，配置修改后重启即可生效
cd "$(dirname "$0")"
exec java -jar ems-corba-gateway-*.jar
EOF
chmod +x dist/start.sh

echo "dist/ 内容："
ls -lh dist/
