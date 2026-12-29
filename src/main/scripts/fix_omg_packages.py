#!/usr/bin/env python3
"""
JacORB 3.9 编译 OMGidl 时忽略 #pragma prefix "omg.org"，
生成包名为 CosNotifyChannelAdmin 而非 org.omg.CosNotifyChannelAdmin。
本脚本将生成物移动到正确路径并修正包名和引用。
注意：JacORB 对子包（如 NamingContextPackage）直接生成到 org/omg/，
     但内部引用仍使用裸的 CosNaming.xxx，也需要一并修正。
"""
import os, re, sys, shutil

out_dir = sys.argv[1]
omg_packages = [
    "CosEventChannelAdmin", "CosEventComm", "CosNaming",
    "CosNotification", "CosNotifyChannelAdmin", "CosNotifyComm",
    "CosNotifyFilter"
]

def fix_content(content):
    """修正裸包引用：CosXxx. -> org.omg.CosXxx."""
    content = re.sub(
        r'^package (' + '|'.join(omg_packages) + r')(\b[^;]*);',
        lambda m: 'package org.omg.' + m.group(1) + m.group(2) + ';',
        content, flags=re.MULTILINE
    )
    for p in omg_packages:
        content = re.sub(r'\b' + p + r'\.', 'org.omg.' + p + '.', content)
    content = content.replace('org.omg.org.omg.', 'org.omg.')
    return content

# Step A：移动顶层 CosXxx/ 目录到 org/omg/CosXxx/，同时修正文件内容
for pkg in omg_packages:
    src_dir = os.path.join(out_dir, pkg)
    dst_root = os.path.join(out_dir, "org", "omg", pkg)
    if not os.path.isdir(src_dir):
        continue
    for root, dirs, files in os.walk(src_dir):
        rel = os.path.relpath(root, src_dir)
        dst_dir = os.path.join(dst_root, rel) if rel != "." else dst_root
        os.makedirs(dst_dir, exist_ok=True)
        for fname in files:
            if not fname.endswith(".java"):
                continue
            with open(os.path.join(root, fname), "r", errors="replace") as f:
                content = f.read()
            with open(os.path.join(dst_dir, fname), "w") as f:
                f.write(fix_content(content))
    shutil.rmtree(src_dir)
    print(f"fixed: {pkg} -> org/omg/{pkg}")

# Step B：修正已在 org/omg/ 下但内部引用仍为裸包名的文件（JacORB 子包直接生成到这里）
omg_root = os.path.join(out_dir, "org", "omg")
for root, dirs, files in os.walk(omg_root):
    for fname in files:
        if not fname.endswith(".java"):
            continue
        fpath = os.path.join(root, fname)
        with open(fpath, "r", errors="replace") as f:
            content = f.read()
        fixed = fix_content(content)
        if fixed != content:
            with open(fpath, "w") as f:
                f.write(fixed)
print("fixed: org/omg subpackage bare refs")
