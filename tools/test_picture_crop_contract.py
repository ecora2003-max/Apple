import io
import unittest
import zipfile

from verify_picture_crop_contract import RESOURCES, read_contract, xml_contract


class PictureCropContractTest(unittest.TestCase):
    # Synthetic method with one switch payload and one catch handler.
    OUTPUT = b"""Class #0
  Class descriptor  : 'Lfixture/Editor;'
  Superclass        : 'Landroid/view/View;'
      name          : 'edit'
      type          : '()V'
      access        : 0x0001 (PUBLIC)
      insns size    : 8 16-bit code units
00001a: 2c00 0300 0000 |0000: sparse-switch v0, 0003 // +00000003
000020:               |0003: sparse-switch-data (4 units)
000028: 0e00           |0007: return-void
      catches       : 1
        0x0000 - 0x0002
          Lfixture/Error; -> 0x0007
      positions     :
        0x0000 line=1
"""

    def parse(self, text=None, payload=b"abcdefgh"):
        return read_contract(io.BytesIO(self.OUTPUT if text is None else text),
                             io.BytesIO(bytes(32) + payload), {"Lfixture/Editor;": {("edit", "()V")}}, {"Lfixture/Editor;"})

    def test_detects_new_key_handler_switch_payload_and_catch_target(self):
        original = self.parse()
        added = self.OUTPUT[self.OUTPUT.index(b"      name"):].replace(b"'edit'", b"'onKeyDown'")
        self.assertNotEqual(original, self.parse(self.OUTPUT + added))
        self.assertNotEqual(original, self.parse(payload=b"abcdEfgh"))
        self.assertNotEqual(original, self.parse(self.OUTPUT.replace(b"-> 0x0007", b"-> 0x0006")))
        self.assertEqual(original, self.parse(self.OUTPUT.replace(b"line=1", b"line=22")))
        with self.assertRaises(ValueError):
            self.parse(payload=b"short")

    def test_requires_complete_proven_method(self):
        for text in (self.OUTPUT.split(b"      name")[0],
                     self.OUTPUT.split(b"      access")[0].replace(b"'()V'", b"'Ljava/lang/String;'"),
                     self.OUTPUT.split(b"      catches")[0],
                     self.OUTPUT.split(b"        0x0000 -")[0],
                     self.OUTPUT.replace(b"          Lfixture/Error; -> 0x0007\n", b""),
                     self.OUTPUT.replace(b"catches       : 1", b"catches       : 2"),
                     self.OUTPUT.replace(b"0003: sparse-switch-data", b"0004: sparse-switch-data"),
                     self.OUTPUT.replace(b"data (4 units)", b"data (4 units) extra")):
            with self.subTest(text=text), self.assertRaises(ValueError):
                self.parse(text)

    def test_rejects_new_qualified_crop_layout(self):
        with zipfile.ZipFile(io.BytesIO(), "w") as apk:
            for path in RESOURCES:
                apk.writestr(path, b"synthetic")
            self.assertEqual(set(xml_contract(apk)), RESOURCES)
            apk.writestr("res/layout-land/fragment_choose_picture.xml", b"different")
            with self.assertRaises(ValueError):
                xml_contract(apk)


if __name__ == "__main__":
    unittest.main()
