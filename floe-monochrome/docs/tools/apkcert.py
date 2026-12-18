import struct, hashlib, sys
b = open(sys.argv[1], 'rb').read()
eocd = b.rfind(b'PK\x05\x06'); cd_off = struct.unpack('<I', b[eocd+16:eocd+20])[0]
assert b[cd_off-16:cd_off] == b'APK Sig Block 42', 'no APK signing block'
size = struct.unpack('<Q', b[cd_off-24:cd_off-16])[0]; blk = b[cd_off-size-8:cd_off-24]
p = 8
def lp(d, o): n = struct.unpack('<I', d[o:o+4])[0]; return d[o+4:o+4+n], o+4+n
names = {0x7109871a: 'v2', 0xf05368c0: 'v3', 0x1b93ad61: 'v3.1'}
while p < len(blk):
    ln = struct.unpack('<Q', blk[p:p+8])[0]; bid = struct.unpack('<I', blk[p+8:p+12])[0]; val = blk[p+12:p+8+ln]; p += 8 + ln
    if bid not in names: continue
    signers, _ = lp(val, 0); signer, _ = lp(signers, 0); sd, _ = lp(signer, 0)
    digests, o = lp(sd, 0); certs, _ = lp(sd, o); cert, _ = lp(certs, 0)
    print(names[bid], ':'.join('%02X' % x for x in hashlib.sha256(cert).digest()))
