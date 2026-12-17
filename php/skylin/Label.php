<?php

require_once "Component.php";
class Label extends Component
{
	private $text;
	private $escape = true;
	public function __construct($text) 
	{
		parent::__construct();
		$this->text = $text;
	}

	/**
	 * Turns the output escaping of this label off, for a label whose text is HTML written by the developer (never for
	 * data from the database or from users). By default the text is escaped with Component::escapeHtml, so "<b>x</b>"
	 * is shown as text.
	 */
	function noEscape()
	{
		$this->escape = false;
		return $this;
	}
	
	function render()
	{
		/*
		if (java_is_null($this->r()))
		{
			$this->setContextParam($this->getRowVarName(),$this->c('defaultRow'));
		}
		*/
		$text = $this->escape ? self::escapeHtml($this->text) : $this->text;
		return '<div id="'.$this->getFullId().'" class="'.$this->getClasses('sky-label').'" '.$this->getStyleFull().'>'.$text.'</div>';
	}
}

?>