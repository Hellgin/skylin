<?php
/*
 * Checks RequestOrigin::allowed(), the cross-site request forgery check of InitRequest.php and restless.php. No dev stack
 * is needed.
 *
 *   php php/tests/request-origin.php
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

require __DIR__.'/../skylin/RequestOrigin.php';

function post($headers)
{
	return RequestOrigin::allowed(array_merge(array('REQUEST_METHOD' => 'POST'), $headers));
}

// ---- Sec-Fetch-Site decides when the browser sends it
check('same-origin', post(array('HTTP_SEC_FETCH_SITE' => 'same-origin', 'HTTP_HOST' => 'intranet.example.test')));
foreach (array('same-site', 'cross-site', 'none', 'SAME-ORIGIN', 'same-origin ', 'unknown') as $site)
{
	check("refused Sec-Fetch-Site $site", !post(array('HTTP_SEC_FETCH_SITE' => $site, 'HTTP_HOST' => 'intranet.example.test')));
}
check('same-site even with a matching Origin', !post(array('HTTP_SEC_FETCH_SITE' => 'same-site',
	'HTTP_ORIGIN' => 'https://intranet.example.test', 'HTTP_HOST' => 'intranet.example.test')));
check('same-origin even with an Origin of another host', post(array('HTTP_SEC_FETCH_SITE' => 'same-origin',
	'HTTP_ORIGIN' => 'https://www.example.test', 'HTTP_HOST' => 'intranet.example.test')));

// ---- without Sec-Fetch-Site, the host of Origin must be the request's Host
foreach (array(
	array('https://intranet.example.test', 'intranet.example.test'),
	array('https://intranet.example.test', 'intranet.example.test:80'),
	array('https://Intranet.Example.Test', 'intranet.example.test'),
	array('http://localhost', 'localhost'),
	array('http://localhost:8080', 'localhost:8080'),
	array('http://[::1]:8080', '[::1]:8080'),
) as $c)
{
	check("Origin {$c[0]} on Host {$c[1]}", post(array('HTTP_ORIGIN' => $c[0], 'HTTP_HOST' => $c[1])));
}
foreach (array(
	array('https://www.example.test', 'intranet.example.test'),
	array('https://intranet.example.test.evil.test', 'intranet.example.test'),
	array('https://example.test', 'intranet.example.test'),
	array('null', 'intranet.example.test'),
	array('file://', 'intranet.example.test'),
	array('https://intranet.example.test', ''),
	array('https://intranet.example.test', null),
) as $c)
{
	check('refused Origin '.$c[0].' on Host '.json_encode($c[1]), !post(array('HTTP_ORIGIN' => $c[0], 'HTTP_HOST' => $c[1])));
}

// ---- neither header: refused (every current browser sends Origin; the JVM's BackendEval.php call sends Sec-Fetch-Site)
check('refused without Sec-Fetch-Site and Origin', !post(array('HTTP_HOST' => 'intranet.example.test')));
check('refused with both empty', !post(array('HTTP_SEC_FETCH_SITE' => '', 'HTTP_ORIGIN' => '', 'HTTP_HOST' => 'intranet.example.test')));

// ---- only POST is checked
foreach (array('GET', 'HEAD') as $method)
{
	check("$method from another site", RequestOrigin::allowed(array('REQUEST_METHOD' => $method,
		'HTTP_SEC_FETCH_SITE' => 'cross-site', 'HTTP_ORIGIN' => 'https://www.example.test', 'HTTP_HOST' => 'intranet.example.test')));
}
check('no REQUEST_METHOD', RequestOrigin::allowed(array()));

echo $failures == 0 ? "\nAll passed\n" : "\n$failures FAILED\n";
exit($failures == 0 ? 0 : 1);
