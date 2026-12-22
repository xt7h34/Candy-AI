// يتحمّل في صفحة التشغيل بعد pyodide.js. بيشغّل ملف Python من ملفات برطمان جوا Pyodide (من غير نت)،
// وبيطبع الناتج على console (التطبيق بيقراه)، والأخطاء بتطلع console.error، وفي الآخر بيطبع العلامة __CANDY_PY_DONE__.
// window.__runPy(filesJson, entry): filesJson = { "path": "content" }, entry = مسار الملف اللي يتشغّل.
(function () {
  var DONE = '__CANDY_PY_DONE__';
  var WRAP = [
    'import sys, runpy, traceback',
    'def __candy_run(path):',
    '    import os',
    '    d = os.path.dirname(path)',
    '    os.chdir(d)',
    '    sys.path.insert(0, d)',
    '    try:',
    '        runpy.run_path(path, run_name="__main__")',
    '    except SystemExit as e:',
    '        if e.code not in (None, 0):',
    '            print("exit code:", e.code, file=sys.stderr)',
    '    except BaseException as e:',
    '        tb = e.__traceback__',
    '        while tb is not None and ("runpy" in tb.tb_frame.f_code.co_filename or tb.tb_frame.f_code.co_name == "__candy_run"):',
    '            tb = tb.tb_next',
    '        traceback.print_exception(type(e), e, tb)',
    ''
  ].join('\n');

  window.__runPy = async function (filesJson, entry, base) {
    try {
      var files = JSON.parse(filesJson);
      var py = await loadPyodide({
        indexURL: base,
        stdout: function (s) { console.log(s); },
        stderr: function (s) { console.error(String(s).split('/proj/').join('')); },
        stdin: function () { return undefined; }   // input() ends at once (EOF) instead of waiting forever
      });
      var root = '/proj';
      py.FS.mkdirTree(root);
      Object.keys(files).forEach(function (p) {
        var full = root + '/' + p.replace(/^\/+/, '');
        var dir = full.substring(0, full.lastIndexOf('/'));
        py.FS.mkdirTree(dir);
        py.FS.writeFile(full, files[p]);
      });
      py.runPython(WRAP);
      await py.runPythonAsync('__candy_run(' + JSON.stringify(root + '/' + entry.replace(/^\/+/, '')) + ')');
    } catch (e) {
      console.error(String(e && e.message ? e.message : e).split('\n').slice(-14).join('\n'));
    }
    console.log(DONE);
  };
})();
