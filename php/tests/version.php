<?php
/*
 * Checks that SKYLIN_VERSION (php/skylin/Version.php) is the version in the poms, so a release that bumps the poms
 * also changes the ?v= on skylin.css and the Skylin scripts. No dev stack is needed.
 *
 *   php php/tests/version.php
 *
 * Exit code 0 when everything passed.
 */
error_reporting(E_ERROR | E_PARSE);
$failures = 0;
function check($name, $ok)
{
	global $failures;
	echo ($ok ? 'PASS  ' : 'FAIL  ').$name."\n";
	if (!$ok) $failures++;
}

require __DIR__.'/../skylin/Version.php';

$root = dirname(__DIR__, 2);
$parent = simplexml_load_file("$root/pom.xml");
check('SKYLIN_VERSION is the parent pom version ('.$parent->version.')', SKYLIN_VERSION === (string) $parent->version);
foreach (array('java', 'web') as $module)
{
	$pom = simplexml_load_file("$root/$module/pom.xml");
	check("$module/pom.xml has the same parent version", (string) $pom->parent->version === (string) $parent->version);
}

echo $failures == 0 ? "\nAll passed\n" : "\n$failures FAILED\n";
exit($failures == 0 ? 0 : 1);
