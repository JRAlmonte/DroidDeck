from pathlib import Path
import os
import subprocess
import tempfile
import unittest

from tools.tests.test_usr2_preload import runner

HOOK_BUILD = Path(__file__).resolve().parents[1] / "nativeguest/build.sh"

PROBE = r"""
#include <dlfcn.h>
#include <stdio.h>
#include <string.h>

#ifdef LIBRARY
int make_through(const char *library, char *name) {
#else
int make_through(const char *library, char *name);
#endif
#ifdef LIBRARY
  void *libc = dlopen(library, RTLD_NOW);
  int (*make)(char *) = libc ? (int (*)(char *))dlsym(libc, "mkstemp") : NULL;
  return make ? make(name) : -1;
}
#else
int main(int argc, char **argv) {
  char name[64];
  snprintf(name, sizeof name, "/dev/shm/ddmk-%s-XXXXXX", argv[2]);
  int fd;
  if (argc > 3 && strcmp(argv[3], "library") == 0) {
    fd = make_through(argv[1], name);
  } else {
    void *libc = dlopen(argv[1], argc > 3 ? RTLD_LAZY | RTLD_NOLOAD : RTLD_NOW);
    int (*make)(char *) = libc ? (int (*)(char *))dlsym(libc, "mkstemp") : NULL;
    fd = make ? make(name) : -1;
  }
  printf("%d\t%s\n", fd >= 0, strrchr(name, '/') + 1);
  return 0;
}
#endif
"""


class NativeHookDlopenLibcTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cc, cls.prefix = runner()
        if cls.cc is None:
            raise unittest.SkipTest("no aarch64 compiler and runner")
        cls.tmp = tempfile.TemporaryDirectory(dir="/tmp")
        tmp = Path(cls.tmp.name)
        cls.hook = tmp / "hook.so"
        subprocess.run(["bash", str(HOOK_BUILD), str(cls.hook), cls.cc], check=True, capture_output=True)
        (tmp / "probe.c").write_text(PROBE)
        cls.probe = tmp / "probe"
        subprocess.run([cls.cc, "-O1", "-shared", "-fPIC", "-DLIBRARY", "-o", str(tmp / "libprobe.so"), str(tmp / "probe.c"), "-ldl"],
                       check=True)
        subprocess.run([cls.cc, "-O1", "-o", str(cls.probe), str(tmp / "probe.c"), f"-L{tmp}", "-lprobe", f"-Wl,-rpath,{tmp}", "-ldl"],
                       check=True)
        cls.shm = tmp / "root/tmp/shm"
        cls.shm.mkdir(parents=True)

    @classmethod
    def tearDownClass(cls):
        cls.tmp.cleanup()

    def make_through(self, library, *more):
        hook_env = {"DDNATV_ROOT": str(self.shm.parent.parent), "LD_PRELOAD": str(self.hook)}
        env = {k: v for k, v in os.environ.items() if k != "LD_PRELOAD"}
        if self.prefix:
            cmd = list(self.prefix) + [arg for key, value in hook_env.items() for arg in ("-E", f"{key}={value}")]
        else:
            cmd = []
            env.update(hook_env)
        out = subprocess.run(cmd + [str(self.probe), library, str(os.getpid()), *more], env=env,
                             capture_output=True, text=True, timeout=120)
        self.assertEqual(out.returncode, 0, out.stderr)
        made, name = out.stdout.strip().split("\t")
        self.assertEqual("1", made, out.stderr)
        made = self.shm / name
        self.addCleanup(lambda: made.unlink(missing_ok=True))
        self.addCleanup(lambda: Path("/dev/shm", name).unlink(missing_ok=True))
        return made, Path("/dev/shm", name)

    def test_mkstemp_looked_up_in_a_libc_handle_makes_its_file_in_the_rootfs(self):
        for library in ("libc.so.6", "/lib/aarch64-linux-gnu/libc.so.6"):
            with self.subTest(library=library):
                inside, outside = self.make_through(library)
                self.assertTrue(inside.exists())
                self.assertFalse(outside.exists())

    def test_the_libc_already_loaded_is_given_to_code_that_asks_past_the_preloads(self):
        inside, outside = self.make_through("libc.so.6", "noload")
        self.assertTrue(outside.exists())
        self.assertFalse(inside.exists())

    def test_a_library_that_asks_for_libc_gets_libc_itself(self):
        inside, outside = self.make_through("libc.so.6", "library")
        self.assertTrue(outside.exists())
        self.assertFalse(inside.exists())


if __name__ == "__main__":
    unittest.main()
