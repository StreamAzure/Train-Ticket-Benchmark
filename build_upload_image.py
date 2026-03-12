import os
import sys
import argparse
from multiprocessing import Pool

PREFIX = "stream"  # 镜像名前缀

base_path = os.getcwd()

def mvn_build():
    """
    1. maven 编译生成所有模块的 jar 包
    """
    print("Starting Maven build...")
    mvn_status = os.system("mvn clean package -DskipTests")
    return mvn_status == 0

def get_ts_services():
    """
    2. 获取所有 ts- 开头的服务目录
    """
    services = []
    list_paths = os.listdir(base_path)
    for p in list_paths:
        full_path = os.path.join(base_path, p)
        if os.path.isdir(full_path) and p.startswith("ts-"):
            if "Dockerfile" in os.listdir(full_path):
                services.append(p)
    return services

def build_single_image(args):
    """
    构建单个服务的镜像
    """
    service_name, version = args
    service_path = os.path.join(base_path, service_name)
    image_full_name = f"{PREFIX}/{service_name}:{version}"
    
    print(f"Building image: {image_full_name}...")
    # 使用 -q 减少日志输出，或者保持原样以便调试
    docker_cmd = f"docker build {service_path} -t {image_full_name}"
    status = os.system(docker_cmd)
    
    if status == 0:
        return (service_name, True)
    else:
        return (service_name, False)

def parallel_docker_build(services, version, threads=8):
    """
    3. 并行构建镜像
    """
    total = len(services)
    print(f"Starting parallel Docker build for {total} services with {threads} threads...")
    
    build_args = [(s, version) for s in services]
    
    with Pool(threads) as p:
        results = p.map(build_single_image, build_args)
    
    failed_services = [name for name, success in results if not success]
    
    print("\n" + "="*30)
    print("All building is done.")
    print(f"Total: {total}, Success: {total - len(failed_services)}, Failed: {len(failed_services)}")
    if failed_services:
        print("Building Failed services: ", failed_services)
    print("="*30)
    return len(failed_services) == 0

if __name__ == '__main__':
    parser = argparse.ArgumentParser(description='TrainTicket Image Builder')
    parser.add_argument('--version', type=str, default='base', help='Image version tag (e.g., base, skywalking)')
    parser.add_argument('--skip-mvn', action='store_true', help='Skip maven build if jar files already exist')
    parser.add_argument('--threads', type=int, default=8, help='Number of parallel build threads')
    
    args = parser.parse_args()

    # 1. Maven 编译
    if not args.skip_mvn:
        if not mvn_build():
            print("mvn build failed")
            sys.exit(1)
    else:
        print("Skipping Maven build as requested.")

    # 2. 获取服务列表
    services = get_ts_services()

    # 3. 并行构建
    success = parallel_docker_build(services, args.version, args.threads)
    if not success:
        sys.exit(1)
