<?php
require_once "Group.php";
class IFrame extends Group
{
	private $url;
	private $onloadE;
	
	/** $urlE is an expression that gives the address (a string of code or a closure); a fixed address goes to setUrl(). */
	public function __construct($urlE = null)
	{
		$this->url = is_null($urlE) ? Expression::literal('') : Expression::toExpression($urlE);
	}

	function setUrl($url)
	{
		$this->url = Expression::literal($url);
		return $this;
	}

	function setUrlE($urlE)
	{
		$this->url = Expression::toExpression($urlE);
		return $this;
	}
	
	function setOnloadE($onloadE)
	{
	    $this->onloadE = Expression::toExpression($onloadE);
	    return $this;
	}
	
	function render()
	{
	    $ol = '';
	    if ($this->onloadE != null)
	    {
	        $ol = 'onload="'.self::escapeHtml(eval($this->onloadE)).'"';
	    }
		return '<div id="'.$this->getFullId().'" style="width:100%;height:100%"><iframe src="'.self::escapeHtml(eval($this->url)).'" seamless="seamless" frameBorder="0" style="width:100%;height:100%" '.$ol.'></iframe></div>';
	}
	
	function postMessage($message)
	{
	   Response::addMessage('postmessage',$this->getFullId().','.$message);
	}
}
?>