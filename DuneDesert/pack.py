"""Build clean release ZIPs from immutable published base assets and new source models."""
import hashlib, pathlib, shutil, subprocess, tempfile, zipfile, uuid, re
P=pathlib.Path
url="https://www.dunerealms.com/downloads/"
bases={
 "network":("Network-78313abbeaac8e79b7318ef384a6d26db42a500f","aec81e43ec98c1b45041e3ae79371ddc3342320d323baf40e834e9d7c3e48575"),
 "774":("Java121-f1765da6ec8e6dc5c9a0604ccdd24b36cdcfa2c4","52fb79bdb0eb6a53f4bc70f43c9aee729114b80c716dbdae731e89c3e459329c"),
 "767":("Java121-bdaf3a2db5482581dd15a9539a04dca08dab836a","f7bc6342c6151ac2ae7df755d52e29db8daaf6b9f4e5c9b75eed6035eaadab21")}
root=P("network/resource-pack/ornithopters/overlay")
models={p.relative_to(root).as_posix():p.read_bytes() for p in root.rglob("*.json") if p.stem in {"deathstill","carryall","water_pouch","stone_burner"}}
assert len(models)==7
proof=P("pack-session-common/src/main/java/com/dunerealms/pack/PackSessionProof.java").read_text()
pack_id=uuid.UUID(re.search(r'PACK_ID = UUID.fromString\("([0-9a-f-]+)"\)',proof).group(1))
manifest=[]
for key,(base,checksum) in bases.items():
    with tempfile.TemporaryDirectory() as work:
        src=P(work)/"base.zip"
        subprocess.run(["curl","-fsS","--retry","2",url+"DuneRealms-"+base+".zip","-o",src],check=True)
        assert hashlib.sha256(src.read_bytes()).hexdigest()==checksum
        target=P(work)/"new.zip"
        with zipfile.ZipFile(src) as old,zipfile.ZipFile(target,"w") as out:
            assert not models.keys() & set(old.namelist())
            for path in sorted(set(old.namelist())|models.keys()):
                assert not path.startswith("/") and ".." not in path.split("/")
                out.writestr(zipfile.ZipInfo(path),models[path] if path in models else old.read(path),compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(target) as check:
            assert not check.testzip() and "pack.mcmeta" in check.namelist()
        digest=hashlib.sha1(target.read_bytes()).hexdigest()
        filename="DuneRealms-"+base.split("-")[0]+"-"+digest+".zip"
        shutil.copyfile(target,P("release")/filename)
        if key=="network":
            P("release/pack.properties").write_text(f"lobby=spacing-guild\nurl={url}{filename}\nsha1={digest}\nid={pack_id}\n")
            with zipfile.ZipFile(target) as gui:
                assert {"assets/dunerealms/font/hydration.json", "assets/dunerealms/textures/gui/hydration.png"} <= set(gui.namelist())
                assert any(name.startswith("assets/uiengine/") for name in gui.namelist())
            # MenuPackPolicy binds source-commit to the immutable filename suffix.
            # The actual build revision is recorded in release/SOURCE_COMMIT.
            P("release/menu-pack.yml").write_text(
                f"url: {url}{filename}\nsha1: {digest}\nsha256: {hashlib.sha256(target.read_bytes()).hexdigest()}\n"
                f"source-commit: {digest}\ndelivery: proxy\npack-id: {pack_id}\n"
                "hydration-hud-version: 1\nbedrock-hydration-hud-version: 1\n"
            )
        else:manifest.append(key+"="+digest)
res=P("DunePackProxy/src/main/resources")
res.mkdir(parents=True,exist_ok=True)
(res/"legacy-packs.properties").write_text("\n".join(manifest)+"\n")

# Publish a complete, validated location table for atomic installation.
baseline=P("DuneDesert/downloads.conf").read_bytes().replace(b"\r\n",b"\n")
assert hashlib.sha256(baseline).hexdigest()=="ff5c22f79c9ea3082ea0185d8963dc7a8f01827b9185a9d05e2a857c1cdb88ae"
out=baseline.decode()
for path in sorted(P("release").glob("DuneRealms-*.zip")):
    out+=f"""
location = /downloads/{path.name} {{
 alias /var/lib/dunerealms-public-downloads/{path.name};
 default_type application/zip;
 add_header Cache-Control "public, max-age=31536000, immutable" always;
}}
"""
P("release/downloads.conf").write_text(out)
