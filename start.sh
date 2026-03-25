#!/bin/bash

# Agent Framework 启动脚本
# 同时启动后端服务和前端开发服务器

# 颜色定义
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}     Agent Framework 启动脚本${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""

# 查找 Java 17
find_java_17() {
    # 常见 Java 17 安装路径
    local java_paths=(
        "$HOME/Library/Java/JavaVirtualMachines/ms-17*/Contents/Home"
        "$HOME/Library/Java/JavaVirtualMachines/corretto-17*/Contents/Home"
        "$HOME/Library/Java/JavaVirtualMachines/zulu-17*/Contents/Home"
        "/Library/Java/JavaVirtualMachines/jdk-17*/Contents/Home"
        "/Library/Java/JavaVirtualMachines/temurin-17*/Contents/Home"
        "/usr/local/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
    )
    
    for path in "${java_paths[@]}"; do
        for expanded_path in $path; do
            if [ -d "$expanded_path" ] && [ -x "$expanded_path/bin/java" ]; then
                echo "$expanded_path"
                return 0
            fi
        done
    done
    
    # 检查 JAVA_HOME
    if [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/java" ]; then
        local version=$($JAVA_HOME/bin/java -version 2>&1 | head -1 | grep -o '17\.[0-9]*')
        if [ -n "$version" ]; then
            echo "$JAVA_HOME"
            return 0
        fi
    fi
    
    return 1
}

# 检查 Node.js
check_node() {
    if ! command -v node &> /dev/null; then
        echo -e "${RED}错误: 未找到 Node.js${NC}"
        echo "请先安装 Node.js 20+"
        exit 1
    fi
    
    local node_version=$(node --version | grep -o 'v[0-9]*' | head -1 | tr -d 'v')
    if [ "$node_version" -lt 20 ]; then
        echo -e "${YELLOW}警告: Node.js 版本较低，建议使用 Node.js 20+${NC}"
    fi
    
    echo -e "${GREEN}✓ Node.js: $(node --version)${NC}"
}

# 设置 Java
JAVA_HOME=$(find_java_17)
if [ -z "$JAVA_HOME" ]; then
    echo -e "${RED}错误: 未找到 Java 17${NC}"
    echo "请安装 Java 17 或设置 JAVA_HOME 环境变量"
    echo "可以从以下地址下载: https://adoptium.net/temurin/releases/?version=17"
    exit 1
fi

export JAVA_HOME
echo -e "${GREEN}✓ Java: $($JAVA_HOME/bin/java -version 2>&1 | head -1)${NC}"

# 检查 Node.js
check_node

echo ""
echo -e "${YELLOW}正在编译后端项目...${NC}"
cd "$(dirname "$0")"
$JAVA_HOME/bin/mvn clean compile -DskipTests -q

if [ $? -ne 0 ]; then
    echo -e "${RED}后端编译失败${NC}"
    exit 1
fi

echo -e "${GREEN}✓ 后端编译成功${NC}"

# 检查前端依赖
echo ""
echo -e "${YELLOW}检查前端依赖...${NC}"
cd agent-ui

if [ ! -d "node_modules" ]; then
    echo "安装前端依赖..."
    npm install
fi

echo -e "${GREEN}✓ 前端依赖就绪${NC}"

cd ..

echo ""
echo -e "${BLUE}========================================${NC}"
echo -e "${GREEN}     启动服务${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""
echo -e "${YELLOW}后端 API 地址: http://localhost:8081${NC}"
echo -e "${YELLOW}前端页面地址: http://localhost:5173${NC}"
echo ""
echo -e "按 ${RED}Ctrl+C${NC} 停止所有服务"
echo ""

# 启动后端（后台）
echo -e "${BLUE}[1/2] 启动后端服务...${NC}"
$JAVA_HOME/bin/mvn spring-boot:run -pl agent-examples -q &
BACKEND_PID=$!

# 等待后端启动
sleep 5

# 启动前端（前台）
echo -e "${BLUE}[2/2] 启动前端服务...${NC}"
cd agent-ui
npm run dev &
FRONTEND_PID=$!

# 捕获 Ctrl+C 信号
cleanup() {
    echo ""
    echo -e "${YELLOW}正在停止服务...${NC}"
    kill $BACKEND_PID 2>/dev/null
    kill $FRONTEND_PID 2>/dev/null
    echo -e "${GREEN}服务已停止${NC}"
    exit 0
}

trap cleanup INT

# 保持脚本运行
wait
