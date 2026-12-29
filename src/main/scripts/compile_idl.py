#!/usr/bin/env python3
"""
增量 IDL 编译入口。
只在 src/main/idl/ 下有文件变化时才重新编译，否则直接跳过。
用法: compile_idl.py <idl_source_dir> <output_dir> <jacorb_cp>
"""
import os, sys, subprocess, shutil, time

idl_src = sys.argv[1]
out_dir  = sys.argv[2]
jacorb_cp = sys.argv[3]
stamp = os.path.join(out_dir, ".stamp")

# --- 增量检查 ---
def max_mtime(directory):
    latest = 0.0
    for root, _, files in os.walk(directory):
        for f in files:
            if f.endswith(".idl"):
                latest = max(latest, os.path.getmtime(os.path.join(root, f)))
    return latest

idl_mtime = max_mtime(idl_src)
if os.path.exists(stamp):
    with open(stamp) as f:
        try:
            stamped = float(f.read().strip())
            if stamped >= idl_mtime:
                print("[compile_idl] IDL unchanged, skipping compilation.")
                sys.exit(0)
        except ValueError:
            pass

print("[compile_idl] IDL changed or first run, recompiling...")

# --- 清空输出目录 ---
if os.path.exists(out_dir):
    shutil.rmtree(out_dir)
os.makedirs(out_dir, exist_ok=True)

omgidl_dir = os.path.join(idl_src, "OMGidl")

def run_idl_compiler(include_dirs, idl_files):
    inc_args = []
    for d in include_dirs:
        inc_args += ["-I", d]
    cmd = ["java", "-cp", jacorb_cp, "org.jacorb.idl.parser"] + inc_args + ["-d", out_dir] + idl_files
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0:
        print(result.stderr)
        sys.exit(result.returncode)
    # JacORB 把错误写到 stderr 但 exit code 可能仍为 0（parser bug）
    for line in result.stderr.splitlines():
        if "SEVERE" in line and "error" in line.lower():
            print("[compile_idl] IDL compiler error:", line)
            sys.exit(1)

# --- Step 1: 编译 OMGidl ---
omg_idls = [
    "CosEventComm.idl", "CosEventChannelAdmin.idl", "CosNotification.idl",
    "CosNotifyComm.idl", "CosNotifyFilter.idl", "CosNotifyChannelAdmin.idl",
    "CosNaming.idl", "TimeBase.idl"
]
run_idl_compiler([omgidl_dir], [os.path.join(omgidl_dir, f) for f in omg_idls])
print("[compile_idl] Step1 OMGidl done.")

# --- Step 2: 修正 OMGidl 包名 ---
fix_script = os.path.join(os.path.dirname(__file__), "fix_omg_packages.py")
result = subprocess.run(["python3", fix_script, out_dir], capture_output=True, text=True)
print(result.stdout.strip())
if result.returncode != 0:
    print(result.stderr)
    sys.exit(result.returncode)
print("[compile_idl] Step2 fix packages done.")

# --- Step 3: 编译所有 MTNM IDL ---
mtnm_idls = sorted(
    os.path.join(idl_src, f)
    for f in os.listdir(idl_src)
    if f.endswith(".idl") and not f.startswith(".")
)
run_idl_compiler([idl_src, omgidl_dir], mtnm_idls)
print("[compile_idl] Step3 MTNM IDL done.")

# --- 写 stamp ---
with open(stamp, "w") as f:
    f.write(str(idl_mtime))
print("[compile_idl] Compilation complete.")
