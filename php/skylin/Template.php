<?php
require_once "Component.php";
class Template extends Component
{
	private $html;
	private $facets = array();
	private $names = array();
	private $types = array();
	//0 - component
	//1 - string
	//2 - string Expression

	private $eventNames = array();
	private $events = array();
	/** The string bindings written without escaping: names as keys, or true for all of them (see noEscape()). */
	private $unescaped = array();
	
	public function __construct($htmlPath = null)
	{
		parent::__construct();
		if($htmlPath != null)
		{
			$this->html = file_get_contents($_SERVER["DOCUMENT_ROOT"].$_SESSION["UTIL"]->getFrameworkParam('SKYLIN_ROOT').'/'.$htmlPath);
		}
		$this->setStringE("amId",'return $this->getAM()->_getJavaObjectId();');
		$this->setStringE("comId",'return $this->getFullId();');
	}

	function setCom($name,$f)
	{
		array_push($this->names,$name);
		array_push($this->facets,$f);
		array_push($this->types,0);
		return $f;
	}
	
	function setString($name,$f)
	{
		array_push($this->names,$name);
		array_push($this->facets,$f);
		array_push($this->types,1);
		return $this;
	}
	
	function setStringE($name,$f)
	{
		array_push($this->names,$name);
		array_push($this->facets,Expression::toExpression($f));
		array_push($this->types,2);
		return $this;
	}
	
	/**
	 * Turns the output escaping of string bindings (setString, setStringE) off: of the bindings named, or of all of them
	 * when no name is given. For a value that is HTML written by the developer, or that goes into a script and is already
	 * encoded for it (json_encode). By default a string binding is escaped with Component::escapeHtml, which is right for
	 * text and attribute values. Components bound with setCom escape themselves.
	 */
	function noEscape(...$names)
	{
		if (count($names) == 0)
		{
			$this->unescaped = true;
		}
		else if ($this->unescaped !== true)
		{
			foreach ($names as $name)
			{
				$this->unescaped[$name] = true;
			}
		}
		return $this;
	}

	private function escapes($name)
	{
		return $this->unescaped !== true && !isset($this->unescaped[$name]);
	}

	function setEventE($name,$e)
	{
	    array_push($this->eventNames,$name);
	    array_push($this->events,Expression::toExpression($e));
	    return $this;
	}
	
	/**
	 * What <skylin_channel> gives the page: the address of this template's custom messages (see the Java class
	 * TemplateChannel), for registerChannel, wsChannelMessage and messageChannel.
	 */
	function getChannel()
	{
		$link = $this->getLinkId();
		if (java_is_null($link) || (string)$link === '0')
		{
			$am = $this->getAM();
			if (is_null($am))
			{
				throw new Exception('A template with <skylin_channel> and no row needs an application with an AM');
			}
			return $am->channel((string)$this->getId());
		}
		$row = $this->r();
		return $row->getAM()->channel($this->a()->getApplicationId(), (string)$this->getId(), $row);
	}
	
	function render()
	{
		$ret = $this->html;
		if (strpos($ret,'<skylin_channel>') !== false)
		{
			$ret = str_replace('<skylin_channel>',$this->getChannel(),$ret);
		}
		
		for ($i = 0;$i < sizeof($this->facets);$i = $i + 1)
		{
			$t = $this->types[$i];
			$f = "";
			$obj = $this->facets[$i];
			if ($t == 0)
			{
				$f = $obj->renderInContext($this->getContext());
			}
			else if ($t == 1)
			{
				$f = $obj;
			}
			else if ($t == 2)
			{
				$f = eval($obj);
			}
			if ($t != 0 && $this->escapes($this->names[$i]))
			{
				$f = self::escapeHtml($f);
			}
			$ret = str_replace('<skylin_'.$this->names[$i].'>',$f,$ret);
		}
		/*
		return '<div id="'.$this->getFullId().'">
				'.$ret.'
				</div>';
		*/
		return $ret;
	}
    function event($id,$name,$data)
    {   
        $i  = array_search($name,$this->eventNames);
        if ($i !== false)
        {
            $this->setContextParam('row',$this->r()->getView()->getRowByLinkId($id));
            if (!$this->getRendered())
            {
                return;
            }
            $this->setContextParam('eventData',$data);
            eval($this->events[$i]);
        }
    }
}

if (isset($_POST['templateEvent']))
{
    require "InitRequest.php";
    $s = explode('x',$_POST['templateEvent'],4);
    Application::getApplication($s[1])->getComponent($s[2])->event($s[3],$_POST['eventName'],$_POST['eventData']);
    Response::send();
}
