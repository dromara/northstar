# 注意：防止文件访问权限问题,请先在Power shell 执行
# set-executionpolicy remotesigned
# 选Y
#
# 功能：
#   1. 创建 c:\northstar_env\ 与 c:\northstar_dist\
#   2. 检查并安装 JDK 25，更新用户 PATH
#   3. 准备 RL 强化学习训练的 Python 环境：在 c:\northstar_env\rl-venv 创建虚拟环境，
#      安装内置 RL 依赖（numpy/torch/gymnasium/pytest，见 $RL_DEPS，
#      与 northstar-rl/training/requirements.txt 保持一致），
#      并写入用户级环境变量 NS_RL_PYTHON 指向该虚拟环境解释器，
#      应用启动时自动使用（未设置时默认的 python 为系统解释器，缺少依赖会导致训练失败）
#      注意：venv 属于运行环境而非源码仓库，生产环境（northstar-dist）下没有 northstar-rl 目录

Add-Type -AssemblyName System.IO
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12


# 下载到northstar_env目录，如无该目录则创建;
echo "Checking c:\northstar_env\"  
$BasePath = "c:\northstar_env\"
If(!(test-path $BasePath)){
   New-Item -Path $BasePath -ItemType Directory
}
# 程序包目录
echo "Checking c:\northstar_dist\"
$DistPath = "c:\northstar_dist\" 
If(!(test-path $DistPath)){
	New-Item -Path $DistPath -ItemType Directory
}
#JDK25下载地址
$JDK25DownloadUrl = "https://download.oracle.com/java/25/latest/jdk-25_windows-x64_bin.msi"

# 检查环境  
function checkCommand([string] $name, [string] $checkPattern){
	$results = Get-Command $name -ErrorAction SilentlyContinue | Where-Object {$_.Version -like $checkPattern}
	return $results.Count -gt 0
}
# 检查服务   
function checkService([string] $name){
	$results = Get-Service $name -ErrorAction SilentlyContinue 
	return $results.Count -gt 0
}

# 下载安装   
function downloadAndInstallMSI([string] $url, [string] $destPath, [string] $fileName){
	$error.Clear()
	if(!(test-path $destPath$fileName)){
		"Start downloading $fileName"
		Invoke-WebRequest -Uri $url -OutFile "$destPath$fileName"
	}
	if($error.Count -eq 0){	
		"Start installing $fileName"
		Start-Process msiexec.exe -ArgumentList "/log log_$fileName.txt /i $destPath$fileName /qr $args" -wait
		"$fileName installed"
	} else {
		"Something wrong with $fileName installing. Retry later."
	}
}

# 设置环境变量  
function setEnvironment([string] $name, [string] $path){
	if([Environment]::getEnvironmentVariable("Path", "User") -like "*$path*"){	
		"$Name environment is ready"
	} else {
		$fullPath = "$path;" + [Environment]::getEnvironmentVariable("Path", "User")
		[Environment]::SetEnvironmentVariable("Path", $fullPath, 'User')
	}
}

# 定位安装目录  
function getInstallPath([string] $basePath, [string] $pattern){
	$path = Get-ChildItem $basePath | Where-Object {$_.Name -like $pattern}
	return $path.fullName
}

# JDK25环境安装  
If(checkCommand java.exe 25*){
    "JDK25 installed"
} else {
	downloadAndInstallMSI $JDK25DownloadUrl $BasePath jdk-25_windows-x64_bin.msi
	$programPath = "C:\Program Files\Java"
	$jdkPath = getInstallPath $programPath jdk-25*
	setEnvironment Java "$jdkPath\bin"
}

$env:Path = [System.Environment]::GetEnvironmentVariable("Path","Machine") + ";" + [System.Environment]::GetEnvironmentVariable("Path","User")

# ---------- Python RL 训练环境 ----------
# RL 训练由 Python 子进程执行 training\train_round.py，依赖 numpy/torch/gymnasium；
# venv 与 JDK 一样属于运行环境，统一安装在 c:\northstar_env\rl-venv（生产环境无 northstar-rl 源码目录），
# 并持久化 NS_RL_PYTHON 告知应用。
$VenvDir = Join-Path $BasePath "rl-venv"
$VenvPython = Join-Path $VenvDir "Scripts\python.exe"
# RL 训练依赖已内置，无需 requirements.txt；新增依赖需同步 northstar-rl/training/requirements.txt
$RL_DEPS = @("torch", "gymnasium", "numpy", "pytest")

# 定位可用的 Python（优先 python，其次 Python Launcher 的 py -3），返回命令名与附加参数
function findPython(){
	if(checkCommand python.exe *){
		return @{ Cmd = "python"; Args = @() }
	}
	if(checkCommand py.exe *){
		return @{ Cmd = "py"; Args = @("-3") }
	}
	return $null
}

$systemPython = findPython
if($null -eq $systemPython){
	"WARNING: 未检测到 Python，跳过 RL 训练环境准备（强化学习训练需要 Python 3.10+，请安装后重跑本脚本）"
} else {
	if(!(Test-Path $VenvPython)){
		"Creating RL training venv: $VenvDir"
		& $systemPython.Cmd @($systemPython.Args) -m venv $VenvDir
	}
	if(Test-Path $VenvPython){
		# 可通过 PIP_INDEX_URL 环境变量指定 pip 镜像（如 https://pypi.tuna.tsinghua.edu.cn/simple）
		$pipArgs = @("install", "--disable-pip-version-check")
		if(-not [string]::IsNullOrWhiteSpace($env:PIP_INDEX_URL)){
			$pipArgs += @("-i", $env:PIP_INDEX_URL)
		}
		"Installing RL training dependencies: $($RL_DEPS -join ' ') ..."
		$pipArgs += $RL_DEPS
		& $VenvPython -m pip install --upgrade pip --disable-pip-version-check -q
		& $VenvPython -m pip @pipArgs
		# 自检：运行一段验证脚本，逐项导入全部 RL 依赖并打印版本，同时校验 Python >= 3.10
		$verifyScript = @'
import sys
if sys.version_info < (3, 10):
    sys.exit(f"Python version too old: {sys.version_info.major}.{sys.version_info.minor}, RL training requires 3.10+")
import importlib.metadata as md
failures = []
for dist in ("torch", "gymnasium", "numpy", "pytest"):
    try:
        __import__(dist)
        print(f"  {dist} {md.version(dist)}")
    except Exception as e:
        failures.append(f"{dist}: {e}")
if failures:
    for f in failures:
        print(f"  FAIL {f}", file=sys.stderr)
    sys.exit(1)
print(f"Python {sys.version.split()[0]}, all RL dependencies verified")
'@
		# 通过 stdin 传入脚本而非 -c 参数：PS 5.1 向原生程序传参时无法正确处理内嵌双引号，会截断 f"..." 字符串
		$verifyScript | & $VenvPython -
		if($LASTEXITCODE -ne 0){
			"WARNING: RL 依赖自检失败（详见上方输出），强化学习训练将不可用。请检查网络后重跑本脚本；如官方源无法访问，可先执行 `$env:PIP_INDEX_URL='https://pypi.tuna.tsinghua.edu.cn/simple' 再重试"
		} else {
			"RL training Python environment ready: $VenvPython"
			# 持久化到用户环境变量（幂等），并刷新当前会话
			if([Environment]::GetEnvironmentVariable("NS_RL_PYTHON", "User") -ne $VenvPython){
				[Environment]::SetEnvironmentVariable("NS_RL_PYTHON", $VenvPython, "User")
			}
			$env:NS_RL_PYTHON = $VenvPython
		}
	} else {
		"WARNING: 虚拟环境创建失败，跳过 RL 依赖安装（强化学习训练需要可用的 Python venv）"
	}
}

