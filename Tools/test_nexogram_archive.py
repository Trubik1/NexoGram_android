from pathlib import Path
import argparse
import os
import shutil
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description="Run offline archive SQLite tests without Gradle")
    parser.add_argument('--sync-fixture', type=Path, help='gram-sync-server/tests/fixtures/mobile-sync.json')
    fixture = parser.parse_args().sync_fixture
    java = Path(__file__).resolve().parents[1] / 'TMessagesProj/src/main/java/com/radolyn/ayugram/nexogram'
    fixtures = Path(__file__).resolve().parent / 'archive-tests'
    deps = Path(os.environ.get('GRADLE_USER_HOME', Path.home() / '.gradle')) / 'caches/modules-2/files-2.1'
    def jar(module):
        return str(next(deps.glob(module + '/*/*.jar')))
    def tool(name):
        return str(Path(os.environ['JAVA_HOME']) / 'bin' / name) if 'JAVA_HOME' in os.environ else shutil.which(name)
    with tempfile.TemporaryDirectory(prefix='nexogram-archive-') as name:
        work = Path(name)
        cp = os.pathsep.join([name, jar('junit/junit/4.13.2'), jar('org.hamcrest/hamcrest-core/1.3'),
                              jar('com.google.code.gson/gson/2.15.0'), jar('org.xerial/sqlite-jdbc/3.41.2.2')])
        # Only the platform imports are substituted. The production methods, SQL and transaction logic run unchanged.
        db = (java/'NexogramArchiveDb.java').read_text(encoding='utf-8')
        src = work / 'NexogramArchiveDb.java'
        src.write_text('\n'.join(line for line in db.splitlines()
                                 if not line.startswith(('import android.', 'import org.telegram.'))), encoding='utf-8')
        subprocess.run([tool('javac'), '-encoding', 'UTF-8', '-proc:none', '-d', name, '-cp', cp, src,
                        java/'NexogramHistory.java', java/'NexogramArchiveSync.java', fixtures/'JdbcPlatform.java',
                        fixtures/'ArchiveDatabaseTest.java', fixtures/'ArchiveContractTest.java'], cwd=work, check=True)
        jvm = [tool('java'), '-Dfile.encoding=UTF-8', '-Darchive.test.dir=' + name]
        tests = ['com.radolyn.ayugram.nexogram.ArchiveDatabaseTest']
        if fixture is not None:
            jvm.append('-Darchive.fixture=' + str(fixture.resolve(strict=True)))
            tests.append('com.radolyn.ayugram.nexogram.ArchiveContractTest')
        subprocess.run(jvm + ['-cp', cp, 'org.junit.runner.JUnitCore'] + tests, cwd=work, check=True)


if __name__ == '__main__':
    main()
