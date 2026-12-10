<?php
/**
 * PHP's session handler, kept by the JVM (bridge command b, Java BridgeSessionHandler).
 * The session id comes from the browser's cookie and becomes part of a file name in the JVM, so only ids of 22 to 128
 * letters, digits and '-' are used (isValidId, checked again in Java). install() turns on session.use_strict_mode, so
 * PHP asks validateId about an id from a cookie and replaces one the JVM does not know with a new id from create_sid.
 */
class BridgeSessionHandler implements SessionHandlerInterface, SessionIdInterface, SessionUpdateTimestampHandlerInterface
{
    private $savePath;
    private $bridgeConnection;
    /** The bridge connection whose close the JVM answered with renew (BridgeSession.renewId), until renewIdIfAsked. */
    private static $idRenewal = null;

    function __construct($con)
    {
    	$this->bridgeConnection = $con;
    }

    /**
     * Uses this handler for the sessions of the request. Call it before session_start().
     * The session cookie is HttpOnly. It is SameSite=Lax unless php.ini sets session.cookie_samesite: the WebSocket
     * server knows a browser only by this cookie, so with SameSite=None another site's page could connect as the user.
     */
    static function install($con)
    {
    	ini_set('session.use_strict_mode', '1');
    	ini_set('session.cookie_httponly', '1');
    	if ((string)ini_get('session.cookie_samesite') === '')
    	{
    		ini_set('session.cookie_samesite', 'Lax');
    	}
    	session_set_save_handler(new BridgeSessionHandler($con), true);
    }

    static function isValidId($id)
    {
    	return is_string($id) && preg_match('/^[A-Za-z0-9-]{22,128}$/D', $id) === 1;
    }
    
    public function open($savePath, $sessionName): bool
    {
    	$this->savePath = $savePath;
    	//return ((string)jvmCall('b,1,'.$savePath.','.session_id().','.$sessionName)) === 'true';
    	$_REQUEST['USING_BRIDGE_SESSION_HANDLER'] = true;
    	//PHP opens before it checks the id; an id that is not valid is replaced next (validateId), so the JVM gets none
    	$id = self::isValidId(session_id()) ? session_id() : '';
    	return ((string)$this->bridgeConnection->jvmCall_internal('b,1,'.$savePath.','.$id.','.$sessionName)) === 'true';
    }
    
    public function read($id): string|false
    {
    	if (!self::isValidId($id))
    	{
    		return false;
    	}
    	//return (string)jvmCall('b,2,'.$id);
    	return (string)$this->bridgeConnection->jvmCall_internal('b,2,'.$id);
    }

    public function write($id, $data): bool
    {
    	if (!self::isValidId($id))
    	{
    		return false;
    	}
    	//return ((string)(new BridgeConnection())->jvmCall_internal('b,3,'.$id.','.$data)) === 'true';
    	return ((string)$this->bridgeConnection->jvmCall_internal('b,3,'.$id.','.$data)) === 'true';
    	//return (string)jvmCall('b,3,'.$id.','.$data);
    }
    
    public function close(): bool
    {
    	if (!self::isValidId(session_id()))
    	{
    		return true;
    	}
    	//return ((string)(new BridgeConnection())->jvmCall_internal('b,4,'.session_id())) === 'true';
    	$ret = (string)$this->bridgeConnection->jvmCall_internal('b,4,'.session_id());
    	//$this->bridgeConnection->jvmCall_internal('6');
    	if ($ret === 'renew')
    	{
    		self::$idRenewal = $this->bridgeConnection;
    		return true;
    	}
    	return $ret === 'true';
    	//return (string)jvmCall('b,4,'.session_id());
    }



    public function destroy($id): bool
    {
    	if (!self::isValidId($id))
    	{
    		return false;
    	}
    	return ((string)$this->bridgeConnection->jvmCall_internal('b,5,'.$id)) === 'true';
    }

    public function gc($maxlifetime): int|false
    {
    	return ((string)$this->bridgeConnection->jvmCall_internal('b,6,'.$maxlifetime)) === 'true' ? 0 : false;
    }

    /** A new id: 128 random bits as 32 hex digits, whatever session.sid_length and sid_bits_per_character say. */
    public function create_sid(): string
    {
    	return bin2hex(random_bytes(16));
    }

    /** session.use_strict_mode: an id from a cookie is used only when it is valid and the JVM knows the session. */
    public function validateId($id): bool
    {
    	return self::isValidId($id) && ((string)$this->bridgeConnection->jvmCall_internal('b,7,'.$id)) === 'true';
    }

    public function updateTimestamp($id, $data): bool
    {
    	return $this->write($id, $data);
    }

    /**
     * True when the request's session cookie names an id that its session gave up for a new one less than 30 seconds
     * ago (BridgeSession.renewId, bridge command b,8): the browser sent the request before the response with the new
     * cookie arrived. Ask it before session_start(), which would give such an id a new, empty session and a cookie
     * that replaces the new id's on its way to the browser.
     */
    static function isRenewedCookie($con)
    {
    	if (!ini_get('session.use_cookies'))
    	{
    		return false;
    	}
    	$id = $_COOKIE[session_name()] ?? null;
    	return self::isValidId($id) && ((string)$con->jvmCall_internal('b,8,'.$id)) === 'true';
    }

    /**
     * Gives the session the new id that BridgeSession.renewId asked for, once the request closed the session and before
     * the response goes out (Response::send): the JVM moves the session to a new id (bridge command i), and the response
     * sets the session cookie to it, with the session cookie's settings, in place of a session cookie set earlier in the
     * request. Not when the headers are already sent or the request does not come from the browser (BackendEval.php
     * defines SKYLIN_BACKEND_EVAL): the JVM keeps asking until a request can set the cookie. The session is not started
     * again under the new id: that would unserialize it a second time, and the components it replaces would unset
     * themselves from the new $_SESSION.
     */
    static function renewIdIfAsked()
    {
    	$con = self::$idRenewal;
    	self::$idRenewal = null;
    	if ($con === null || defined('SKYLIN_BACKEND_EVAL') || headers_sent() || session_status() === PHP_SESSION_ACTIVE
    		|| !ini_get('session.use_cookies'))
    	{
    		return;
    	}
    	$id = (string)$con->jvmCall_internal('i');
    	if (!self::isValidId($id))
    	{
    		return;
    	}
    	session_id($id);
    	$name = session_name();
    	$otherCookies = array();
    	foreach (headers_list() as $header)
    	{
    		if (stripos($header, 'Set-Cookie:') === 0 && strpos(ltrim(substr($header, 11)), $name.'=') !== 0)
    		{
    			$otherCookies[] = $header;
    		}
    	}
    	header_remove('Set-Cookie');
    	foreach ($otherCookies as $header)
    	{
    		header($header, false);
    	}
    	$p = session_get_cookie_params();
    	setcookie($name, $id, array('expires' => $p['lifetime'] > 0 ? time() + $p['lifetime'] : 0, 'path' => $p['path'],
    		'domain' => $p['domain'], 'secure' => $p['secure'], 'httponly' => $p['httponly'], 'samesite' => $p['samesite']));
    }
}
?>