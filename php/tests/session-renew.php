<?php
/*
 * Checks the session id renewal of BridgeSessionHandler (BridgeSession.renewId in Java): after the request closed the
 * session, renewIdIfAsked asks the JVM for the new id only when close answered renew, and the response's session
 * cookie becomes the new id, with the session cookie's settings, in place of the one set earlier in the request; and
 * isRenewedCookie, which java.php asks before session_start, tells a cookie of an id the JVM says was renewed. A stub
 * stands in for the bridge connection. Response headers need a web SAPI, so the test runs itself again with the
 * php-cgi next to the php that started it.
 *
 *   php php/tests/session-renew.php
 *
 * Exit code 0 when everything passed.
 */
if (PHP_SAPI === 'cli')
{
	$cgi = dirname(PHP_BINARY).DIRECTORY_SEPARATOR.(PHP_OS_FAMILY === 'Windows' ? 'php-cgi.exe' : 'php-cgi');
	if (!is_file($cgi))
	{
		echo "FAIL  needs $cgi: response headers need a web SAPI\n";
		exit(1);
	}
	//not -q: php-cgi suppresses the headers by taking them as sent, and nothing could set one
	exec(escapeshellarg($cgi).' '.escapeshellarg(__FILE__), $lines, $code);
	$body = implode("\n", $lines);
	$start = strpos($body, "\n\n");
	echo ($start === false ? $body : substr($body, $start + 2))."\n";
	exit($code);
}

ob_start();   // headers cannot be set once anything was sent; the report is printed at the end
error_reporting(E_ERROR | E_PARSE);
$failures = 0;
function check($name, $ok)
{
	global $failures;
	echo ($ok ? 'PASS  ' : 'FAIL  ').$name."\n";
	if (!$ok) $failures++;
}

require __DIR__.'/../skylin/bridge/BridgeSessionHandler.php';

class StubConnection
{
	public $calls = array();
	public $answers = array();   // by command, e.g. 'b,4' => 'renew'; anything else answers true

	function jvmCall_internal($command)
	{
		$this->calls[] = $command;
		return $this->answers[$command] ?? $this->answers[substr($command, 0, 3)] ?? 'true';
	}
}

function cookies($name)
{
	return array_values(array_filter(headers_list(), function($h) use ($name) { return stripos($h, 'Set-Cookie: '.$name.'=') === 0; }));
}

$old = 'renew-old-0123456789abcdef01';
$new = '0123456789abcdef0123456789abcdef';
$con = new StubConnection();
$con->answers = array('b,2' => '', 'i' => $new);
ini_set('session.use_strict_mode', '1');
ini_set('session.use_cookies', '1');
ini_set('session.cookie_httponly', '1');
ini_set('session.cookie_samesite', 'Lax');
ini_set('session.cookie_path', '/');
session_set_save_handler(new BridgeSessionHandler($con), true);

// ---- close answers true: nothing to do
session_id($old);
session_start();
session_write_close();
BridgeSessionHandler::renewIdIfAsked();
check('without renew from close, PHP does not ask for a new id', !in_array('i', $con->calls, true));
check('and the id stays', session_id() === $old);

// ---- close answers renew
$con->calls = array();
$con->answers['b,4'] = 'renew';
setcookie('other', 'kept');
session_id($old);
session_start();
$_SESSION['x'] = 1;
$before = cookies('PHPSESSID');
check('the request had set the cookie of the old id', count($before) === 1 && strpos($before[0], 'PHPSESSID='.$old.';') !== false);
session_write_close();
BridgeSessionHandler::renewIdIfAsked();
check('PHP asks for the new id once it closed the session', array_slice($con->calls, -2) === array('b,4,'.$old, 'i'));
check('the session has the new id', session_id() === $new);
$after = cookies('PHPSESSID');
check('the response sets one session cookie, of the new id', count($after) === 1 && strpos($after[0], 'PHPSESSID='.$new.';') !== false);
check('with the session cookie settings: path, HttpOnly, SameSite', count($after) === 1 && strpos($after[0], 'path=/') !== false
	&& stripos($after[0], 'HttpOnly') !== false && strpos($after[0], 'SameSite=Lax') !== false);
check('another cookie of the response is kept', count(cookies('other')) === 1 && strpos(cookies('other')[0], 'other=kept') !== false);
$con->calls = array();
BridgeSessionHandler::renewIdIfAsked();
check('the next call asks only when close answers renew again', $con->calls === array());

// ---- the JVM gives no id (the session ended, or its file could not be moved)
$con->answers['i'] = '';
session_start();
session_write_close();
BridgeSessionHandler::renewIdIfAsked();
check('without an id from the JVM the id stays', session_id() === $new && strpos(cookies('PHPSESSID')[0], 'PHPSESSID='.$new.';') !== false);

// ---- a request from the JVM (BackendEval.php) cannot set the cookie
$con->answers['i'] = 'ffffffffffffffffffffffffffffffff';
define('SKYLIN_BACKEND_EVAL', true);
session_start();
session_write_close();
$con->calls = array();
BridgeSessionHandler::renewIdIfAsked();
check('BackendEval.php does not ask for the new id, the JVM keeps asking', $con->calls === array() && session_id() === $new);

// ---- a request with an id its session just gave up (java.php refuses it before session_start)
$probe = new StubConnection();
$_COOKIE['PHPSESSID'] = $old;
$probe->answers['b,8,'.$old] = 'true';
check('a cookie of a renewed id is known as renewed', BridgeSessionHandler::isRenewedCookie($probe) === true
	&& $probe->calls === array('b,8,'.$old));
$probe->answers['b,8,'.$old] = 'false';
check('a cookie of an id that was not renewed is not', BridgeSessionHandler::isRenewedCookie($probe) === false);
$probe->calls = array();
$_COOKIE['PHPSESSID'] = '/../../victim-0123456789abcdef';
check('a cookie that is not a valid id is not asked about', BridgeSessionHandler::isRenewedCookie($probe) === false && $probe->calls === array());
unset($_COOKIE['PHPSESSID']);
check('nor a request without the cookie', BridgeSessionHandler::isRenewedCookie($probe) === false && $probe->calls === array());
$_COOKIE['PHPSESSID'] = $old;
ini_set('session.use_cookies', '0');
check('nor one when sessions do not use cookies', BridgeSessionHandler::isRenewedCookie($probe) === false && $probe->calls === array());
ini_set('session.use_cookies', '1');
unset($_COOKIE['PHPSESSID']);

ob_end_flush();
echo $failures == 0 ? "\nAll passed\n" : "\n$failures FAILED\n";
exit($failures == 0 ? 0 : 1);
