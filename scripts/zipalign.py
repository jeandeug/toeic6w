"""Minimal zipalign: rewrites a zip so every stored (uncompressed) entry's data starts on a
4-byte boundary, and keeps resources.arsc stored. Compressed entries are copied as is."""
import struct
import sys
import zipfile

src, dst = sys.argv[1], sys.argv[2]
zin = zipfile.ZipFile(src)
out = open(dst, "wb")
central = []

for info in zin.infolist():
    raw = zin.read(info.filename)
    name = info.filename.encode("utf-8")
    stored = info.compress_type == zipfile.ZIP_STORED or info.filename == "resources.arsc"
    if stored:
        data = raw
        method = 0
    else:
        import zlib
        co = zlib.compressobj(9, zlib.DEFLATED, -15)
        data = co.compress(raw) + co.flush()
        method = 8
    crc = zipfile.crc32(raw) & 0xFFFFFFFF
    offset = out.tell()
    header_len = 30 + len(name)
    extra = b""
    if stored:
        pad = (4 - (offset + header_len) % 4) % 4
        extra = b"\x00" * pad
    dostime = (info.date_time[3] << 11) | (info.date_time[4] << 5) | (info.date_time[5] // 2)
    dosdate = ((info.date_time[0] - 1980) << 9) | (info.date_time[1] << 5) | info.date_time[2]
    flags = 0x800  # utf-8 names
    out.write(struct.pack("<IHHHHHIIIHH", 0x04034B50, 20, flags, method, dostime, dosdate,
                          crc, len(data), len(raw), len(name), len(extra)))
    out.write(name)
    out.write(extra)
    out.write(data)
    central.append((name, method, dostime, dosdate, crc, len(data), len(raw), offset, flags))

cd_start = out.tell()
for name, method, dostime, dosdate, crc, csize, usize, offset, flags in central:
    out.write(struct.pack("<IHHHHHHIIIHHHHHII", 0x02014B50, 20, 20, flags, method, dostime, dosdate,
                          crc, csize, usize, len(name), 0, 0, 0, 0, 0, offset))
    out.write(name)
cd_end = out.tell()
out.write(struct.pack("<IHHHHIIH", 0x06054B50, 0, 0, len(central), len(central),
                      cd_end - cd_start, cd_start, 0))
out.close()

# self-check
z = zipfile.ZipFile(dst)
assert z.testzip() is None
with open(dst, "rb") as f:
    for i in z.infolist():
        if i.compress_type == zipfile.ZIP_STORED:
            f.seek(i.header_offset + 26)
            n, e = struct.unpack("<HH", f.read(4))
            assert (i.header_offset + 30 + n + e) % 4 == 0, i.filename
print("aligned", len(central), "entries")
