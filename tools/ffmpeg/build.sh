#!/usr/bin/env bash
# ffmpeg rút gọn cho PlayerM (Windows x64): ffmpeg chỉ gồm những gì PlayerM dùng (components.txt), thay bản
# BtbN đầy đủ (ffmpeg.exe 139 MB).
#
#   tools/ffmpeg/build.sh <win64|native> <thư mục ra>
#
# Phỏng theo công thức ffmpeg của Mister Download Manager (https://github.com/anefzaoui/misterdownloadmanager,
# tools/ffmpeg/build.sh, GPL 3; readerPM chép nguyên ở nhánh ffmpeg-build): cùng bản ffmpeg 9.1, cùng bộ biên dịch
# llvm-mingw, cùng cách "--disable-everything rồi bật từng dòng", cùng bước kiểm. PlayerM chỉ đọc và giải mã nên
# bỏ LAME, Opus, libvpx, OpenH264, OpenSSL của MDM; giữ zlib và dav1d (giải mã AV1).
#
# Chạy trên Linux x86-64 có curl, make, nasm, meson, ninja, pkg-config, python3, zip. Mọi nguồn tải đúng bản và
# kiểm SHA-256 trước khi giải nén. Thư viện ffmpeg dựng dạng DLL dùng chung (ffmpeg.exe và ffprobe.exe chung
# một bộ), zlib và dav1d gộp vào trong; không cần DLL nào ngoài của Windows (kiểm ở cuối).
# Ra: playerm-ffmpeg-<bản ffmpeg>-<PLAYERM_BUILD>-win64.zip, trong có bin/ (ffmpeg.exe, ffprobe.exe, DLL,
# README.txt ghi nguồn và dòng configure, LICENSE-*.txt). Bản LGPL 2.1 trở lên (không bật phần GPL nào),
# TLS cho https bằng Schannel của Windows.
#
# native: dựng cho chính máy Linux đang chạy (cc của máy, không tải llvm-mingw) để thử danh sách thành phần.
set -euo pipefail

TARGET=${1:?đích: win64 hoặc native}
OUT=$(mkdir -p "${2:?thư mục ra}" && cd "$2" && pwd)
HERE=$(cd "$(dirname "$0")" && pwd)
WORK=${WORK:-$PWD/ffmpeg-build-$TARGET}
JOBS=${JOBS:-$(nproc)}

PLAYERM_BUILD=20261221
FFMPEG_VERSION=9.1

# tên|link|sha256|đích (all hoặc win). Bản và mã kiểm giống công thức MDM 20261203.
SOURCES=(
  "ffmpeg|https://ffmpeg.org/releases/ffmpeg-9.1.tar.xz|1a4d394ae63d190a526cd052eb4415c156b5c5e2df37efab41a7de0b8fde2433|all"
  "llvm-mingw|https://github.com/mstorsjo/llvm-mingw/releases/download/20261117/llvm-mingw-20261117-ucrt-ubuntu-22.04-x86_64.tar.xz|e7a15a49a2ea95e9f3d8a9d0cfabe5052a4b10fb4777cc54de5a8c27b64bb701|win"
  "zlib|https://github.com/madler/zlib/releases/download/v1.4/zlib-1.4.tar.gz|02dd159783677a749c04adbdd02b55b8a2bcc7e054f51b76b549199a916ad584|win"
  "dav1d|https://downloads.videolan.org/pub/videolan/dav1d/1.5.5/dav1d-1.5.5.tar.xz|ca96b1d0ba3f01f55de7231d775892b64994ba061aaeeaaa4f662a390b3abf9e|all"
)
# Thử trong máy không vào được ffmpeg.org: FFMPEG_URL / FFMPEG_SHA256 chỉ nguồn khác (chỉ dùng với native).
if [ -n "${FFMPEG_URL:-}" ]; then
  [ "$TARGET" = native ] || { echo "FFMPEG_URL chỉ dùng để thử (native)" >&2; exit 2; }
  SOURCES[0]="ffmpeg|$FFMPEG_URL|${FFMPEG_SHA256:?FFMPEG_SHA256}|all"
fi

case "$TARGET" in
  win64) WIN=1; TRIPLE=x86_64-w64-mingw32; ARCH=x86_64 ;;
  native) WIN= ;;
  *) echo "không biết đích $TARGET" >&2; exit 2 ;;
esac
uses() { [ "$1" = all ] || { [ "$1" = win ] && [ -n "$WIN" ]; }; }

mkdir -p "$WORK/dl" "$WORK/src"
PREFIX="$WORK/prefix"
mkdir -p "$PREFIX/include" "$PREFIX/lib/pkgconfig"

fetch() {
  local name=$1 url=$2 sum=$3 file="$WORK/dl/$1-${2##*/}"
  if [ ! -f "$file" ]; then curl -fsSL --retry 3 -o "$file.tmp" "$url" && mv "$file.tmp" "$file"; fi
  echo "$sum  $file" | sha256sum -c --quiet - || { echo "$name: sai SHA-256" >&2; rm -f "$file"; exit 1; }
  rm -rf "$WORK/src/$name" && mkdir -p "$WORK/src/$name"
  tar -xf "$file" -C "$WORK/src/$name" --strip-components=1
}
for s in "${SOURCES[@]}"; do
  IFS='|' read -r name url sum for <<<"$s"
  if uses "$for"; then fetch "$name" "$url" "$sum"; fi
done

if [ -n "$WIN" ]; then
  export PATH="$WORK/src/llvm-mingw/bin:$PATH"
  export CC=$TRIPLE-clang CXX=$TRIPLE-clang++ AR=llvm-ar RANLIB=llvm-ranlib NM=llvm-nm STRIP=llvm-strip
  SYSROOT="$WORK/src/llvm-mingw/$TRIPLE/lib"
else
  export CC=${CC:-cc} CXX=${CXX:-c++} AR=${AR:-ar} RANLIB=${RANLIB:-ranlib} NM=${NM:-nm} STRIP=${STRIP:-strip}
fi
export CFLAGS="-O2 -I$PREFIX/include" CXXFLAGS="-O2 -I$PREFIX/include" LDFLAGS="-L$PREFIX/lib"
export PKG_CONFIG_LIBDIR="$PREFIX/lib/pkgconfig" PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig"

# zlib (MKV/MP4 nén đầu, PNG): Windows dựng từ nguồn; native dùng zlib của máy.
if [ -n "$WIN" ]; then
  ( cd "$WORK/src/zlib"
    for c in adler32 compress crc32 deflate gzclose gzlib gzread gzwrite infback inffast inflate \
             inftrees trees uncompr zutil; do $CC $CFLAGS -c $c.c -o $c.o; done
    $AR rcs "$PREFIX/lib/libz.a" ./*.o
    cp zlib.h zconf.h "$PREFIX/include/" )
fi

# dav1d: giải mã AV1 (ffmpeg tự nó chỉ giải AV1 bằng phần cứng).
if [ -n "$WIN" ]; then
  cross="$WORK/cross-$TARGET.ini"
  cat >"$cross" <<EOF
[binaries]
c = '$TRIPLE-clang'
cpp = '$TRIPLE-clang++'
ar = 'llvm-ar'
strip = 'llvm-strip'
windres = '$TRIPLE-windres'
nasm = 'nasm'
[host_machine]
system = 'windows'
cpu_family = '$ARCH'
cpu = '$ARCH'
endian = 'little'
EOF
  crossarg=(--cross-file "$cross")
else
  crossarg=()
fi
( cd "$WORK/src/dav1d"
  rm -rf build
  meson setup build "${crossarg[@]}" --prefix="$PREFIX" --libdir=lib --buildtype=release \
    --default-library=static -Denable_tools=false -Denable_tests=false >/dev/null
  ninja -C build install >/dev/null )

# Thư viện tĩnh có thể ghi tên thư viện C++/pthreads dạng DLL: gộp bản tĩnh của bộ biên dịch (dưới).
sed -i -E 's/ -l(stdc\+\+|c\+\+|pthread)\b//g' "$PREFIX"/lib/pkgconfig/*.pc

# ffmpeg: tắt hết, rồi bật từng dòng của components.txt.
enable=()
while read -r kind name _; do
  case "$kind" in ''|'#'*) continue ;; esac
  enable+=("--enable-$kind=$name")
done <"$HERE/components.txt"

if [ -n "$WIN" ]; then
  system=(--enable-cross-compile --target-os=mingw32 --arch=$ARCH --cross-prefix=$TRIPLE- --cc="$CC" --cxx="$CXX"
    --windres=$TRIPLE-windres --ar=llvm-ar --ranlib=llvm-ranlib --nm=llvm-nm --strip=llvm-strip
    --extra-ldflags="-L$PREFIX/lib"
    --extra-libs="$SYSROOT/libc++.a $SYSROOT/libunwind.a $SYSROOT/libwinpthread.a"
    --enable-w32threads --enable-schannel)
else
  system=(--extra-ldflags="-L$PREFIX/lib" --extra-libs="-lpthread -lm" --enable-pthreads)
  # native: TLS của máy (gnutls) nếu có, không thì bỏ https
  if PKG_CONFIG_LIBDIR= pkg-config --exists gnutls 2>/dev/null; then system+=(--enable-gnutls); fi
fi

build="$WORK/src/ffmpeg/build"
rm -rf "$build" && mkdir -p "$build"
( cd "$build"
  ../configure --prefix="$WORK/ffmpeg" "${system[@]}" --pkg-config=pkg-config \
    --pkg-config-flags=--static --extra-cflags="-I$PREFIX/include" \
    --disable-everything --disable-autodetect --disable-debug --disable-doc --disable-static \
    --enable-shared --disable-avdevice --disable-ffplay --enable-network --enable-zlib --enable-libdav1d \
    "${enable[@]}" >"$WORK/configure.txt" || { tail -n 40 ffbuild/config.log >&2; exit 1; }
  make -j"$JOBS" >/dev/null && make install >/dev/null )

# Mọi dòng đã xin phải có (configure lặng lẽ bỏ thành phần thiếu thư viện; native không có TLS thì bỏ qua https/tls).
python3 - "$HERE/components.txt" "$build/config_components.h" "$TARGET" <<'EOF'
import re, sys
wanted = [l.split()[:2] for l in open(sys.argv[1], encoding="utf-8") if l.strip() and not l.startswith("#")]
have = set(re.findall(r"#define CONFIG_(\w+) 1", open(sys.argv[2]).read()))
skip = {"https protocol", "tls protocol"} if sys.argv[3] == "native" else set()
missing = [f"{k} {n}" for k, n in wanted if f"{n}_{k}".upper() not in have and f"{k} {n}" not in skip]
sys.exit("chưa dựng: " + ", ".join(missing) if missing else 0)
EOF

if [ -z "$WIN" ]; then
  echo "native: $WORK/ffmpeg/bin/ffmpeg (LD_LIBRARY_PATH=$WORK/ffmpeg/lib)"
  exit 0
fi

name="playerm-ffmpeg-$FFMPEG_VERSION-$PLAYERM_BUILD-$TARGET"
pack="$WORK/pack/$name"
rm -rf "$WORK/pack"
bin="$pack/bin"
mkdir -p "$bin"
cp "$WORK/ffmpeg/bin/"*.exe "$WORK/ffmpeg/bin/"*.dll "$bin/"
$STRIP --strip-unneeded "$bin/"*
src="$WORK/src"
cp "$src/ffmpeg/COPYING.LGPLv2.1" "$bin/LICENSE-ffmpeg.txt"
cp "$src/zlib/LICENSE" "$bin/LICENSE-zlib.txt"
cp "$src/dav1d/COPYING" "$bin/LICENSE-dav1d.txt"
{
  echo "ffmpeg $FFMPEG_VERSION for PlayerM ($TARGET, build $PLAYERM_BUILD)"
  echo "Recipe adapted from Mister Download Manager's tools/ffmpeg (https://github.com/anefzaoui/misterdownloadmanager)."
  echo
  echo "FFmpeg is licensed under the GNU Lesser General Public License 2.1 or later (LICENSE-ffmpeg.txt);"
  echo "this build enables no GPL part. It contains dav1d (BSD) and zlib (zlib licence): LICENSE-*.txt."
  echo
  echo "Sources (SHA-256):"
  for s in "${SOURCES[@]}"; do
    IFS='|' read -r n u h for <<<"$s"
    if uses "$for"; then echo "  $u"; echo "    $h"; fi
  done
  echo
  echo "Configured with:"
  grep -o 'FFMPEG_CONFIGURATION "[^"]*"' "$build/config.h" | sed 's/^FFMPEG_CONFIGURATION //; s/"//g' \
    | sed "s#$WORK#<build>#g" | fold -s -w 100 | sed 's/^/  /'
} >"$bin/README.txt"
sed -i 's/$/\r/' "$bin/"*.txt

# Chỉ cần DLL của Windows và của chính nó.
python3 - "$bin" <<'EOF'
import pathlib, re, subprocess, sys
own = {p.name.lower() for p in pathlib.Path(sys.argv[1]).glob("*.dll")}
system = re.compile(r"(kernel32|user32|advapi32|bcrypt|ncrypt|crypt32|secur32|ws2_32|ole32|shell32|"
                    r"shlwapi|psapi|gdi32|api-ms-win-crt-[a-z0-9-]+|api-ms-win-core-[a-z0-9-]+)\.dll")
bad = []
for f in sorted(pathlib.Path(sys.argv[1]).glob("*.[ed][xl][el]")):
    out = subprocess.run(["llvm-readobj", "--coff-imports", str(f)], capture_output=True, text=True, check=True).stdout
    for dll in sorted({d.lower() for d in re.findall(r"Name: (\S+\.dll)", out, re.I)}):
        if dll not in own and not system.fullmatch(dll):
            bad.append(f"{f.name} cần {dll}")
sys.exit("\n".join(bad) if bad else 0)
EOF

( cd "$WORK/pack" && rm -f "$OUT/$name.zip" && zip -qr -X "$OUT/$name.zip" "$name" )
ls -l "$OUT/$name.zip"
du -b "$bin"/* | sort -n
