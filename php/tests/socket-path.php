<?php
/*
 * Checks that skylinBridgeSocketPath() (php/skylin/bridge/BridgeConnection.php) returns, for every OS, the path that
 * BridgeListener.bridgeSocketPath returns in the JVM; there is no configuration, so the two must match or the bridge
 * does not connect. No dev stack is needed.
 *
 *   php php/tests/socket-path.php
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

require __DIR__.'/../skylin/bridge/BridgeConnection.php';

$java = file_get_contents(dirname(__DIR__, 2).'/java/src/main/java/com/distantmelody/framework/skylin/bridge/BridgeListener.java');
preg_match('/String bridgeSocketPath\(String osName\)\s*\{(.*?)\n\t\}/s', $java, $body);
preg_match_all('/return "((?:[^"\\\\]|\\\\.)*)";/', $body[1] ?? '', $returns);
//the Java string literals, unescaped: "C:\\x" is C:\x
$javaPaths = array_map('stripcslashes', $returns[1]);
check('BridgeListener.bridgeSocketPath has the Windows, macOS and default paths', count($javaPaths) === 3);

foreach (array('Windows' => 0, 'Darwin' => 1, 'Linux' => 2, 'BSD' => 2) as $osFamily => $i)
{
	$php = skylinBridgeSocketPath($osFamily);
	check("$osFamily: $php", isset($javaPaths[$i]) && $php === $javaPaths[$i]);
}

echo $failures == 0 ? "\nAll passed\n" : "\n$failures FAILED\n";
exit($failures == 0 ? 0 : 1);
