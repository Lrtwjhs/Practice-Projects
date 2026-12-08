#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
布局-代码交叉校验：把 res/layout/*.xml 里每个 id 的真实控件类型解析出来，
再扫描 Java 里所有 (Type) findViewById(R.id.xxx) / (Type) x.getParent() 强转，
找出类型对不上的地方——这类错误编译期查不出，只在真机运行时崩。
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LAYOUT_DIR = os.path.join(ROOT, 'res', 'layout')
SRC_DIR = os.path.join(ROOT, 'src')

# 收集 layout 文件里 id -> 控件类型（含 android:id 引用 @id/xxx）
id_to_type = {}          # id 名 -> 控件标签
id_to_file = {}          # id 名 -> 所在 layout
id_parent_type = {}      # id 名 -> 其父容器标签（用于 getParent() 强转校验）

for fn in sorted(os.listdir(LAYOUT_DIR)):
    if not fn.endswith('.xml'):
        continue
    path = os.path.join(LAYOUT_DIR, fn)
    try:
        tree = ET.parse(path)
    except Exception as e:
        print('[SKIP] %s 解析失败: %s' % (fn, e))
        continue
    root = tree.getroot()
    parent_stack = [root.tag]
    for el in root.iter():
        # 建立父子关系
        pass
    # 手动递归，拿到每个 id 及其父容器
    def walk(node, parents):
        for child in list(node):
            aid = child.get('{http://schemas.android.com/apk/res/android}id')
            if aid and aid.startswith('@id/'):
                name = aid[4:]
                id_to_type[name] = child.tag
                id_to_file[name] = fn
                if parents:
                    id_parent_type[name] = parents[-1]
            walk(child, parents + [child.tag])
    walk(root, [])

# 收集 R.id.xxx -> id 名
r_id_map = {}
rjava = os.path.join(SRC_DIR, 'com', 'lumina', 'weather', 'R.java')
if os.path.exists(rjava):
    with open(rjava, 'r', encoding='utf-8') as f:
        for m in re.finditer(r'public static final int (\w+)\s*=\s*0x([0-9a-fA-F]+);', f.read()):
            r_id_map[m.group(1)] = m.group(2)

# 扫描 Java 强转
cast_re = re.compile(
    r'\(\s*([A-Z][A-Za-z0-9_]*)\s*\)\s*'
    r'(?:[A-Za-z0-9_.()\s]*?)\.findViewById\(\s*R\.id\.(\w+)\s*\)'
)
parent_cast_re = re.compile(
    r'\(\s*([A-Z][A-Za-z0-9_]*)\s*\)\s*'
    r'(?:[A-Za-z0-9_.()\s]*?)\.getParent\(\)'
)

problems = []
checked = 0

for dirpath, _, files in os.walk(SRC_DIR):
    for fn in files:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dirpath, fn)
        with open(p, 'r', encoding='utf-8') as f:
            lines = f.readlines()
        for ln, line in enumerate(lines, 1):
            code = line.split('//')[0]
            for typ, rid in cast_re.findall(code):
                checked += 1
                actual = id_to_type.get(rid)
                if actual is None:
                    problems.append((p, ln, '%s <- findViewById(R.id.%s)：布局里找不到该 id' % (typ, rid)))
                elif actual != typ and actual.rsplit('.', 1)[-1] != typ.rsplit('.', 1)[-1]:
                    problems.append((p, ln, '%s <- findViewById(R.id.%s)：布局实际是 <%s>（%s）'
                                     % (typ, rid, actual, id_to_file.get(rid))))
            for typ in parent_cast_re.findall(code):
                checked += 1
                if typ == 'View':
                    continue  # View 是安全的向上转型
                # 找出被取 parent 的变量名，反查它的类型
                m = re.search(r'\(\s*%s\s*\)\s*([A-Za-z0-9_.]+)\.getParent\(\)' % typ, code)
                if not m:
                    continue
                var = m.group(1).split('.')[-1]
                # 变量来源：this.cityList = (LinearLayout) findViewById(R.id.cityList)
                vid = None
                m2 = re.search(r'this\.%s\s*=\s*[^;]*?findViewById\(R\.id\.(\w+)\)' % re.escape(var),
                               ''.join(lines))
                if m2:
                    vid = m2.group(1)
                else:
                    m3 = re.search(r'\b%s\s*=\s*[^;]*?findViewById\(R\.id\.(\w+)\)' % re.escape(var),
                                   ''.join(lines))
                    if m3:
                        vid = m3.group(1)
                if vid:
                    actual = id_parent_type.get(vid, '?')
                    if actual != typ:
                        problems.append((p, ln, '%s <- %s.getParent()：%s(id=%s) 的父容器是 <%s>（%s）'
                                         % (typ, var, vid, vid, actual, id_to_file.get(vid))))
                else:
                    problems.append((p, ln, '%s <- %s.getParent()：无法静态确定 %s 的父容器类型，需人工核对'
                                     % (typ, var, var)))

# ---- 三处资源表一致性：ids.xml / public.xml / R.java 必须完全对齐 ----
ids_xml = os.path.join(ROOT, 'res', 'values', 'ids.xml')
public_xml = os.path.join(ROOT, 'res', 'values', 'public.xml')
ids_names = set()
public_map = {}
if os.path.exists(ids_xml):
    with open(ids_xml, 'r', encoding='utf-8') as f:
        ids_names = set(re.findall(r'<item\s+type="id"\s+name="(\w+)"', f.read()))
if os.path.exists(public_xml):
    with open(public_xml, 'r', encoding='utf-8') as f:
        for m in re.finditer(r'<public\s+type="id"\s+name="(\w+)"\s+id="0x([0-9a-fA-F]+)"', f.read()):
            public_map[m.group(1)] = m.group(2).lower()

r_map = {}
rjava = os.path.join(SRC_DIR, 'com', 'lumina', 'weather', 'R.java')
if os.path.exists(rjava):
    with open(rjava, 'r', encoding='utf-8') as f:
        for m in re.finditer(r'public static final int (\w+)\s*=\s*0x([0-9a-fA-F]+);', f.read()):
            r_map[m.group(1)] = m.group(2).lower()

for name in sorted(ids_names):
    if name not in public_map:
        problems.append(('res/values/public.xml', 0, 'ids.xml 里的 id "%s" 在 public.xml 中缺失' % name))
    if name not in r_map:
        problems.append(('R.java', 0, 'ids.xml 里的 id "%s" 在 R.java 中缺失' % name))
for name in sorted(set(public_map) | set(r_map)):
    if name in ids_names and name in public_map and name in r_map:
        if public_map[name] != r_map[name]:
            problems.append(('R.java', 0, 'id "%s" 取值不一致：public.xml=0x%s，R.java=0x%s'
                             % (name, public_map[name], r_map[name])))

# 布局里引用了但三处表里没有的 id —— aapt2 编译期会报错，这里提前拦
for name in sorted(id_to_type):
    if name not in ids_names:
        problems.append(('res/layout', 0, '布局使用了 @id/%s，但 ids.xml / public.xml / R.java 里没有登记' % name))

# ---- 反向检查：代码里 findViewById(R.id.xxx) 的 xxx 必须真的存在于某个布局 ----
# 否则 findViewById 返回 null，后续解引用直接 NPE 崩溃
used_ids = set()
for dirpath, _, files in os.walk(SRC_DIR):
    for fn in files:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dirpath, fn)
        with open(p, 'r', encoding='utf-8') as f:
            content = f.read()
        for m in re.finditer(r'findViewById\(\s*R\.id\.(\w+)\s*\)', content):
            used_ids.add((m.group(1), os.path.relpath(p, ROOT)))

# 非布局类 id（由 values/ 里的资源声明，如 drawable、color 等）不在此校验范围
non_layout_ids = set()
for vf in ('res/values/ids.xml', 'res/values/public.xml'):
    pth = os.path.join(ROOT, vf.replace('/', os.sep))
    if os.path.exists(pth):
        with open(pth, 'r', encoding='utf-8') as f:
            txt = f.read()
        for m in re.finditer(r'<public\s+type="(?!id")\w+"\s+name="(\w+)"', txt):
            non_layout_ids.add(m.group(1))

for rid, srcfile in sorted(used_ids):
    if rid not in id_to_type and rid not in non_layout_ids:
        problems.append((srcfile, 0,
                         '代码 findViewById(R.id.%s)，但没有任何布局定义这个 id —— 取到 null 会 NPE' % rid))

print('解析到布局 id: %d 个' % len(id_to_type))
print('检查强转点: %d 处' % checked)
if problems:
    print('\n=== 发现 %d 处类型不匹配 ===' % len(problems))
    for p, ln, msg in problems:
        print('  %s:%d  %s' % (os.path.relpath(p, ROOT), ln, msg))
    sys.exit(1)
else:
    print('\n所有强转类型与布局实际控件类型一致')
