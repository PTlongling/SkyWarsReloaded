"""Static link check of a plugin's classes.

1. Every method/field reference whose owner is one of our own classes must resolve to a member
   declared in that class or one of its supertypes (supertypes outside our packages are assumed fine,
   except java.lang.Object which only has its own methods).
2. Every concrete class must implement all abstract methods of our own interfaces/abstract classes.

Usage: python -I linkcheck.py <javap.exe> <classes_dir> <out_file>"""
import os
import re
import subprocess
import sys

OWN = ('com/walrusone/', 'me/rayzr522/', 'com/dumptruckman/')
OBJECT_METHODS = {'<init>', 'equals', 'hashCode', 'toString', 'getClass', 'notify', 'notifyAll', 'wait', 'clone', 'finalize'}

javap, root, out_file = sys.argv[1:4]

names = []
for dp, _, fs in os.walk(root):
    for f in fs:
        if f.endswith('.class'):
            rel = os.path.relpath(os.path.join(dp, f), root).replace(os.sep, '/')[:-6]
            if rel.startswith(OWN):
                names.append(rel)

classes = {}
header_re = re.compile(r'^(?:[\w$.]+ )*(class|interface) ([\w$.]+)(?:<.*?>)?(?: extends ([\w$.<>, ?]+?))?(?: implements ([\w$.<>, ?]+?))? \{$')
ref_re = re.compile(r'// (Method|InterfaceMethod|Field) ([\w/$]+)\.("?<?[\w$]+>?"?):(\S+)')


def strip_generics(s):
    depth = 0
    out = ''
    for ch in s:
        if ch == '<':
            depth += 1
        elif ch == '>':
            depth -= 1
        elif depth == 0:
            out += ch
    return out


def run_batch(batch):
    cmd = [javap, '-c', '-p', '-s', '-cp', root] + [n.replace('/', '.') for n in batch]
    return subprocess.run(cmd, capture_output=True, text=True, encoding='utf-8', errors='replace').stdout


current = None
pending_member = None
for i in range(0, len(names), 60):
    for line in run_batch(names[i:i + 60]).splitlines():
        s = line.strip()
        m = header_re.match(s)
        if m and not line.startswith(' '):
            kind, cname, sup, ifs = m.groups()
            cname = cname.replace('.', '/')
            sup_list = [x.strip().replace('.', '/') for x in strip_generics(sup or '').split(',') if x.strip()]
            if_list = [x.strip().replace('.', '/') for x in strip_generics(ifs or '').split(',') if x.strip()]
            if kind == 'interface':
                if_list, sup_list = sup_list, []
            current = cname
            classes[cname] = {
                'interface': kind == 'interface',
                'abstract': ' abstract ' in (' ' + s + ' ') or kind == 'interface',
                'super': sup_list[0] if sup_list else 'java/lang/Object',
                'interfaces': if_list,
                'members': {},
                'refs': [],
            }
            pending_member = None
            continue
        if current is None:
            continue
        if line.startswith('  ') and not line.startswith('    ') and s.endswith(';') and not s.startswith('//'):
            decl = s[:-1]
            if '(' in decl:
                before = decl.split('(')[0].split()
                mname = before[-1] if before else None
                if mname and (mname.replace('.', '/') == current or
                              ('.' in mname and mname.split('.')[-1] == current.split('/')[-1].split('$')[-1])):
                    mname = '<init>'
            else:
                parts = decl.split('=')[0].split()
                mname = parts[-1] if parts else None
            padded = ' ' + decl + ' '
            is_abstract = ' abstract ' in padded or (classes[current]['interface'] and '(' in decl and
                                                      ' default ' not in padded and ' static ' not in padded and
                                                      ' private ' not in padded)
            pending_member = (mname, is_abstract)
            continue
        if s.startswith('descriptor:') and pending_member:
            mname, is_abstract = pending_member
            if mname:
                classes[current]['members'][(mname, s.split(':', 1)[1].strip())] = is_abstract
            pending_member = None
            continue
        for rm in ref_re.finditer(line):
            kind, owner, mname, desc = rm.groups()
            classes[current]['refs'].append((kind, owner, mname.strip('"'), desc))


def find_member(owner, name, desc, seen=None):
    seen = set() if seen is None else seen
    if owner in seen:
        return False
    seen.add(owner)
    if owner == 'java/lang/Object':
        return name in OBJECT_METHODS
    c = classes.get(owner)
    if c is None:
        return not owner.startswith(OWN)
    if (name, desc) in c['members']:
        return True
    if not desc.startswith('('):
        for (n, d) in c['members']:
            if n == name and not d.startswith('('):
                return True
    return any(find_member(sup, name, desc, seen) for sup in [c['super']] + c['interfaces'])


def implemented(cname, name, desc, seen=None):
    seen = set() if seen is None else seen
    if cname in seen:
        return False
    seen.add(cname)
    c = classes.get(cname)
    if c is None:
        return not cname.startswith(OWN)
    if (name, desc) in c['members'] and not c['members'][(name, desc)]:
        return True
    return any(implemented(sup, name, desc, seen) for sup in [c['super']] + c['interfaces'])


def abstract_methods(cname, seen=None):
    seen = set() if seen is None else seen
    if cname in seen or cname not in classes:
        return set()
    seen.add(cname)
    c = classes[cname]
    res = {k for k, ab in c['members'].items() if ab and k[1].startswith('(')}
    for sup in [c['super']] + c['interfaces']:
        res |= abstract_methods(sup, seen)
    return res


problems = []
missing_types = set()
for cname, c in classes.items():
    for kind, owner, name, desc in c['refs']:
        if owner.startswith('['):
            continue
        if owner.startswith(OWN) and owner not in classes:
            missing_types.add((owner, cname))
            continue
        if not find_member(owner, name, desc):
            problems.append('%s -> %s.%s %s' % (cname, owner, name, desc))
    if not c['abstract'] and not c['interface']:
        for (name, desc) in abstract_methods(cname):
            if not implemented(cname, name, desc):
                problems.append('%s does not implement %s %s' % (cname, name, desc))

with open(out_file, 'w', encoding='utf-8') as f:
    f.write('classes=%d refs=%d\n' % (len(classes), sum(len(c['refs']) for c in classes.values())))
    f.write('missing own types (%d):\n' % len(missing_types))
    for o, c in sorted(missing_types):
        f.write('  %s (used by %s)\n' % (o, c))
    f.write('unresolved members / unimplemented methods (%d):\n' % len(set(problems)))
    for p in sorted(set(problems)):
        f.write('  ' + p + '\n')
print('problems=%d missing_types=%d' % (len(set(problems)), len(missing_types)))
